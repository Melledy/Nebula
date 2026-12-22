package emu.nebula.game.character;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.bson.Document;
import org.bson.types.Binary;
import org.bson.types.ObjectId;

import dev.morphia.annotations.Entity;
import dev.morphia.annotations.Id;
import dev.morphia.annotations.Indexed;
import dev.morphia.annotations.PostLoad;
import dev.morphia.annotations.PreLoad;
import emu.nebula.GameConstants;
import emu.nebula.Nebula;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.CharItemExpDef;
import emu.nebula.data.resources.CharRaritySequenceDef;
import emu.nebula.data.resources.CharacterArchiveDef;
import emu.nebula.data.resources.CharacterDef;
import emu.nebula.data.resources.TalentGroupDef;
import emu.nebula.database.GameDatabaseObject;
import emu.nebula.game.achievement.AchievementCondition;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.player.Player;
import emu.nebula.game.player.PlayerChangeInfo;
import emu.nebula.game.quest.QuestCondition;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Notify.Skin;
import emu.nebula.proto.Notify.SkinChange;
import emu.nebula.proto.Public.AffinityInfo;
import emu.nebula.proto.Public.Char;
import emu.nebula.proto.Public.CharGemPreset;
import emu.nebula.proto.Public.CharGemSlot;
import emu.nebula.proto.Public.Honor;
import emu.nebula.proto.Public.UI32;
import emu.nebula.proto.PublicStarTower.StarTowerChar;
import emu.nebula.proto.PublicStarTower.StarTowerCharGem;
import emu.nebula.server.error.ErrorCode;
import emu.nebula.server.error.NebulaException;
import emu.nebula.util.Bitset;
import emu.nebula.util.ints.CustomIntArray;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import lombok.Getter;
import us.hebi.quickbuf.RepeatedInt;

@Getter
@Entity(value = "characters", useDiscriminator = false)
public class GameCharacter implements GameDatabaseObject {
    @Id 
    private ObjectId uid;
    @Indexed
    private int playerUid;
    
    private transient CharacterDef data;
    private transient Player player;
    
    private int charId;
    private int advance;
    private int level;
    private int exp;
    private boolean favorite;
    private int affinityLevel;
    private int affinityExp;
    private int skin;
    private int[] skills;
    private Bitset talents;
    private long createTime;
    
    // Archive stories
    private IntSet archives;
    
    // Affinity stories (Memory recollection)
    private IntSet plots;
    
    // Seen potentials
    private Int2IntMap seenPotentials;
    private IntSet receivedPotentialRewards;
    
    // Gems
    private int gemPresetIndex;
    private List<CharacterGemPreset> gemPresets;
    private CharacterGemSlot[] gemSlots;
    
    // Phone/Heartlink
    private CharacterContact contact;
    
    @Deprecated // Morphia only!
    public GameCharacter() {
        
    }
    
    public GameCharacter(Player player, int charId) {
        this(player, GameData.getCharacterDataTable().get(charId));
    }
    
    public GameCharacter(Player player, CharacterDef data) {
        this.player = player;
        this.playerUid = player.getUid();
        this.charId = data.getId();
        this.data = data;
        
        this.level = 1;
        this.skin = data.getDefaultSkinId();
        this.skills = new int[] {1, 1, 1, 1, 1};
        this.talents = new Bitset();
        this.gemPresets = new ArrayList<>();
        this.gemSlots = new CharacterGemSlot[GameConstants.CHARACTER_MAX_GEM_SLOTS];
        
        this.seenPotentials = new Int2IntOpenHashMap();
        this.receivedPotentialRewards = new IntOpenHashSet();
        this.contact = new CharacterContact(this);
        
        this.createTime = Nebula.getCurrentServerTime();
    }
    
    public void setPlayer(Player player) {
        this.player = player;
    }

    public void setData(CharacterDef data) {
        // Sanity check
        if (this.data != null || data.getId() != this.getCharId()) {
            return;
        }
        
        // Set data
        this.data = data;
        
        // Check contacts
        if (this.contact == null) {
            this.contact = new CharacterContact(this);
            this.save();
        } else {
            this.contact.setCharacter(this);
        }
    }
    
    public ElementType getElementType() {
        return this.getData().getElementType();
    }
    
    public boolean isMaster() {
        return this.getData().getGrade() == 1;
    }
    
    public void setLevel(int level) {
        this.level = level;
    }
    
    public void setAdvance(int advance) {
        this.advance = advance;
    }
    
    public void setFavorite(boolean b) {
        this.favorite = b;
    }

    public void setAffinityLevel(int level) {
        this.affinityLevel = Math.max(level, 0);
        this.affinityExp = 0;
    }

    public int getMaxGainableExp() {
        if (this.getLevel() >= this.getMaxLevel()) {
            return 0;
        }
        
        int maxLevel = this.getMaxLevel();
        int max = 0;
        
        for (int i = this.getLevel() + 1; i <= maxLevel; i++) {
            var data = GameData.getCharacterUpgradeDataTable().get(i);
            
            if (data != null) {
                max += data.getExp();
            }
        }
        
        return Math.max(max - this.getExp(), 0);
    }
    
    public int getMaxExp() {
        if (this.getLevel() >= this.getMaxLevel()) {
            return 0;
        }
        
        var data = GameData.getCharacterUpgradeDataTable().get(this.level + 1);
        return data != null ? data.getExp() : 0;
    }
    
    public int getMaxLevel() {
        return 10 + (this.getAdvance() * 10);
    }
    
    public void addExp(int amount) {
        // Setup
        int expRequired = this.getMaxExp();
        int oldLevel = this.getLevel();

        // Add exp
        this.exp += amount;

        // Check for level ups
        while (this.exp >= expRequired && expRequired > 0) {
            this.level += 1;
            this.exp -= expRequired;
            
            expRequired = this.getMaxExp();
        }
        
        // Clamp exp
        if (this.getLevel() >= this.getMaxLevel()) {
            this.exp = 0;
        }
        
        // Check if we leveled up
        if (this.level > oldLevel) {
            // Trigger quest
            this.getPlayer().trigger(QuestCondition.CharacterUpTotal, this.level - oldLevel);
            // Trigger any achievements
            this.getPlayer().getCharacters().triggerCharacterAchievements(this);
        }
        
        // Save to database
        this.save();
    }
    
    // Handlers
    
    public PlayerChangeInfo upgrade(ItemParamMap params) {
        // Calculate exp gained
        int exp = 0;
        
        // Check if item is an exp item
        for (var entry : params.entries()) {
            var data = GameData.getCharItemExpDataTable().get(entry.getIntKey());
            if (data == null) return null;
            
            exp += data.getExpValue() * entry.getIntValue();
        }
        
        // Clamp exp gain
        exp = Math.min(this.getMaxGainableExp(), exp);
        
        // Calculate gold required
        params.add(GameConstants.GOLD_ITEM_ID, (int) Math.ceil(exp * 0.15D));
        
        // Verify that the player has the items
        if (!this.getPlayer().getInventory().hasItems(params)) {
            return null;
        }
        
        // Remove items
        var changes = this.getPlayer().getInventory().removeItems(params, null);
        
        // Add exp
        this.addExp(exp);
        
        // Success
        return changes.setSuccess(true);
    }
    
    private CharRaritySequenceDef getRaritySequence(int advanceLvl) {
        for (var sequence : GameData.getCharRaritySequenceDataTable()) {
            if (sequence.getGrade() == this.getData().getGrade() && sequence.getAdvanceLvl() == advanceLvl) {
                return sequence;
            }
        }
        
        return null;
    }
    
    private int getWorldClassMaxAdvance() {
        int maxAdvance = this.getAdvance();
        int worldClass = this.getPlayer().getLevel();
        
        while (true) {
            var sequence = this.getRaritySequence(maxAdvance + 1);
            
            if (sequence == null || worldClass < sequence.getWorldClassLimit()) {
                return maxAdvance;
            }
            
            maxAdvance++;
        }
    }
    
    public PlayerChangeInfo advance() {
        // Make sure the player's world class allows this advance
        var sequence = this.getRaritySequence(this.getAdvance() + 1);
        
        if (sequence == null || this.getPlayer().getLevel() < sequence.getWorldClassLimit()) {
            return null;
        }
        
        // Get advance data
        int advanceId = (this.getData().getAdvanceGroup() * 100) + (this.advance + 1);
        var data = GameData.getCharacterAdvanceDataTable().get(advanceId);
        
        if (data == null) {
            return null;
        }
        
        // Verify that the player has the items
        if (!this.getPlayer().getInventory().hasItems(data.getMaterials())) {
            return null;
        }
        
        // Remove items
        var changes = this.getPlayer().getInventory().removeItems(data.getMaterials(), null);
        
        // Add advance level
        this.advance++;
        
        // Check if we need to add skin
        if (this.getAdvance() == this.getData().getAdvanceSkinUnlockLevel()) {
            // Set advance skin
            this.skin = this.getData().getAdvanceSkinId();
            
            // Add next packages
            this.getPlayer().addNextPackage(
                NetMsgId.character_skin_gain_notify, 
                Skin.newInstance().setNew(UI32.newInstance().setValue(this.getSkin()))
            );
            this.getPlayer().addNextPackage(
                NetMsgId.character_skin_change_notify, 
                SkinChange.newInstance().setCharId(this.getCharId()).setSkinId(this.getSkin())
            );
            
            // Set flag for player to update character skins in their handbook
            this.getPlayer().getCharacters().setUpdateCharHandbook(true);
        }
        
        // Save to database
        this.save();
        
        // Trigger quest/achievement
        this.getPlayer().trigger(AchievementCondition.CharacterAdvanceTotal, 1);
        
        // Success
        return changes.setSuccess(true);
    }
    
    public PlayerChangeInfo advanceAuto(ItemParamMap params) {
        // Get the highest advance the player's world class allows
        int targetAdvance = this.getWorldClassMaxAdvance();
        
        if (targetAdvance <= this.getAdvance()) {
            return null;
        }
        
        // Collect the exp item types, cheapest first so that as little exp as possible is wasted
        var expItems = new ArrayList<CharItemExpDef>();
        
        for (var entry : params.entries()) {
            var data = GameData.getCharItemExpDataTable().get(entry.getIntKey());
            if (data == null) return null;
            
            expItems.add(data);
        }
        
        expItems.sort(Comparator.comparingInt(CharItemExpDef::getExpValue));
        
        // Verify that the player has the items
        if (!this.getPlayer().getInventory().hasItems(params)) {
            return null;
        }
        
        // Amounts left to use of each exp item
        var remaining = params.clone();
        
        // Track everything we consume
        var change = new PlayerChangeInfo();
        int startAdvance = this.getAdvance();
        
        // Exp taken from items but not applied yet, and the next item type to take
        int expPool = 0;
        int expIndex = 0;
        
        while (this.getAdvance() < targetAdvance) {
            // Level up to this advance's level cap
            int needed = this.getMaxGainableExp();
            
            if (needed > 0) {
                // Calculate the gold required
                int gold = (int) Math.ceil(needed * 0.15D);
                
                if (!this.getPlayer().getInventory().hasItem(GameConstants.GOLD_ITEM_ID, gold)) {
                    break;
                }
                
                // Take exp items until we have enough exp for this level cap
                var used = new ItemParamMap();
                
                while (expPool < needed && expIndex < expItems.size()) {
                    var item = expItems.get(expIndex);
                    int available = remaining.get(item.getItemId());
                    
                    if (available <= 0) {
                        expIndex++;
                        continue;
                    }
                    
                    remaining.add(item.getItemId(), -1);
                    used.add(item.getItemId(), 1);
                    expPool += item.getExpValue();
                }
                
                // Stop if we still don't have enough exp
                if (expPool < needed) {
                    break;
                }
                
                // Consume the exp items and gold
                this.getPlayer().getInventory().removeItems(used, change);
                this.getPlayer().getInventory().removeItem(GameConstants.GOLD_ITEM_ID, gold, change);
                
                // Add exp
                this.addExp(needed);
                expPool -= needed;
            }
            
            // Stop if we didn't reach the level cap
            if (this.getLevel() < this.getMaxLevel()) {
                break;
            }
            
            // Advance
            var advanceChange = this.advance();
            if (advanceChange == null) break;
            
            change.add(advanceChange);
        }
        
        // Fail if nothing happened
        if (this.getAdvance() == startAdvance && change.isEmpty()) {
            return null;
        }
        
        // Success
        return change.setSuccess(true);
    }
    
    public PlayerChangeInfo upgradeSkill(int index) {
        // TODO check player level to make sure they can advance this character
        
        // Sanity check
        if (index < 0 || index >= this.getSkills().length) {
            return null;
        }
        
        // Get advance data
        int upgradeId = (this.getData().getSkillsUpgradeGroup(index) * 100) + this.getSkills()[index];
        var data = GameData.getCharacterSkillUpgradeDataTable().get(upgradeId);
        
        if (data == null) {
            return null;
        }
        
        // Verify that the player has the items
        if (!this.getPlayer().getInventory().hasItems(data.getMaterials())) {
            return null;
        }
        
        // Remove items
        var changes = this.getPlayer().getInventory().removeItems(data.getMaterials(), null);
        
        // Add skill level
        this.skills[index]++;
        
        // Save to database
        this.save();
        
        // Success
        return changes.setSuccess(true);
    }
    
    public PlayerChangeInfo unlockTalent(TalentGroupDef talentGroup) {
        // Get talent item
        int talentItemId = this.getData().getFragmentsId();
        int talentItemCount = this.getPlayer().getInventory().getItemCount(talentItemId);
        int unlockCount = (int) Math.floor(talentItemCount / 6); // Max unlock count
        
        // Sanity check
        if (unlockCount <= 0) {
            return null;
        }
        
        // Amount of talents unlocked
        int amount = 0;
        var nodes = new IntArrayList();
        
        // Unlock talents
        for (var talent : talentGroup.getTalents()) {
            // Skip unlocked talents
            if (this.getTalents().isSet(talent.getIndex())) {
                continue;
            }
            
            // Set bit
            this.getTalents().setBit(talent.getIndex());
            
            // Add nodes
            nodes.add(talent.getId());
            amount++;
            
            // Set last talent if we unlocked everything
            if (talent.getSort() == 10) {
                this.getTalents().setBit(talentGroup.getMainTalent().getIndex());
                nodes.add(talentGroup.getMainTalent().getId());
            }
            
            // End
            if (amount >= unlockCount) {
                break;
            }
        }
        
        // Skip if we didn't unlock anything
        if (nodes.size() <= 0) {
            return null;
        }
        
        // Remove items
        var changes = getPlayer().getInventory().removeItem(talentItemId, amount * 6);
        changes.setExtraData(nodes);
        
        // Save to database
        this.save();
        
        // Success
        return changes.setSuccess(true);
    }
    
    public boolean setSkin(int skinId) {
        // Sanity check
        if (this.skin == skinId) {
            return false;
        }
        
        // Make sure we have the skin
        if (!getPlayer().getInventory().hasSkin(skinId)) {
            return false;
        }
        
        // Set skin
        this.skin = skinId;
        
        // Save
        this.save();
        
        // Success
        return true;
    }
    
    // Affinity
    
    public int getMaxAffinityExp() {
        var data = GameData.getAffinityLevelDataTable().get(this.affinityLevel + 1);
        return data != null ? data.getNeedExp() : 0;
    }
    
    public void addAffinityExp(int amount, PlayerChangeInfo change) {
        // Setup
        int expRequired = this.getMaxAffinityExp();

        // Add exp
        this.affinityExp += amount;

        // Check for level ups
        while (this.affinityExp >= expRequired && expRequired > 0) {
            // Level up affinity and reset exp required
            this.affinityLevel += 1;
            this.affinityExp -= expRequired;
            
            expRequired = this.getMaxAffinityExp();
            
            // Add honor title if we meet the requirements
            if (this.affinityLevel == GameConstants.AFFINITY_HONOR_UNLOCK_LEVEL && this.getData().getHonor() != null) {
                var proto = Honor.newInstance().setNewId(this.getData().getHonor().getId());
                change.add(proto);
            }
        }
        
        // Clamp exp
        if (expRequired <= 0) {
            this.affinityExp = 0;
        }
        
        // Save to database
        this.save();
    }

    public PlayerChangeInfo sendGift(ItemParamMap items) {
        // Verify that the player has the items
        if (!this.getPlayer().getInventory().hasItems(items)) {
            return null;
        }
        
        // Caluclate amount of exp to gain
        var charDescription = this.getData().getDes();
        int exp = 0;
        int count = 0;
        
        for (var item : items) {
            // Get data
            var gift = GameData.getAffinityGiftDataTable().get(item.getIntKey());
            if (gift == null) {
                return null;
            }
            
            // Calculate amount
            double amount = gift.getBaseAffinity() * item.getIntValue();
            
            if (charDescription.isPreferGift(gift)) {
                amount = amount * 1.5D;
            } else if (charDescription.isHateGift(gift)) {
                amount = amount * 0.8D;
            }
            
            // Add
            exp += (int) amount;
            count += item.getIntValue();
        }
        
        // Sanity check
        if (exp <= 0) {
            return null;
        }
        
        // Remove items
        var change = this.getPlayer().getInventory().removeItems(items);
        
        // Add affinity exp
        this.addAffinityExp(exp, change);
        
        // Trigger quest/achievement
        this.getPlayer().trigger(QuestCondition.GiftGiveTotal, count);
        
        // Success
        return change;
    }
    
    public PlayerChangeInfo recvPlotReward(int plotId) {
        // Create change info
        var change = new PlayerChangeInfo();
        
        // Sanity check to prevent players from recving rewards over and over again from the same plot
        if (this.getPlots() != null && this.getPlots().contains(plotId)) {
            return change;
        }
        
        // Get data
        var plot = GameData.getPlotDataTable().get(plotId);
        
        // Sanity check to make sure we can complete this plot quest
        if (plot == null || plot.getChar() != this.getCharId() || plot.getUnlockAffinityLevel() > this.getAffinityLevel()) {
            return change;
        }
        
        // Complete plot
        if (this.plots == null) {
            this.plots = new IntOpenHashSet();
        }
        
        this.getPlots().add(plotId);
        
        // Update to database
        this.save();
        
        // Add items
        this.getPlayer().getInventory().addItems(plot.getRewards(), change);
        
        // Success
        return change;
    }
    
    public PlayerChangeInfo recvArchiveReward(CharacterArchiveDef archive) {
        // Sanity check to prevent players from recving rewards over and over again from the same archive
        if (this.getArchives() != null && this.getArchives().contains(archive.getId())) {
            return null;
        }
        
        // Sanity check to make sure we can complete this archive
        if (archive.getUnlockAffinityLevel() > this.getAffinityLevel()) {
            return null;
        }
        
        // Make sure archive has rewards
        if (archive.getArchReward() == 0) {
            return null;
        }
        
        // Complete archive
        if (this.archives == null) {
            this.archives = new IntOpenHashSet();
        }
        
        this.getArchives().add(archive.getId());
        
        // Update to database
        this.save();
        
        // Add items
        return this.getPlayer().getInventory().addItem(archive.getArchReward(), archive.getArchRewardQuantity());
    }
    
    // Gems
    
    public boolean hasGemPreset(int index) {
        return index >= 0 && index < this.getGemPresets().size();
    }
    
    public CharacterGemPreset getCurrentGemPreset() {
        return this.getGemPreset(this.getGemPresetIndex());
    }
    
    public CharacterGemPreset getGemPreset(int presetIndex) {
        while (this.getGemPresetIndex() >= this.getGemPresets().size()) {
            this.getGemPresets().add(new CharacterGemPreset(this));
        }
        
        return this.getGemPresets().get(presetIndex);
    }
    
    public boolean setCurrentGemPreset(int index) {
        // Sanity check
        if (index < 0 || index >= GameConstants.CHARACTER_MAX_GEM_PRESETS) {
            return false;
        }
        
        // Set current preset and save to database
        this.gemPresetIndex = index;
        this.save();
        
        // Success
        return true;
    }
    
    public boolean renameGemPreset(int index, String name) {
        // Sanity check
        if (index < 0 || index >= GameConstants.CHARACTER_MAX_GEM_PRESETS) {
            return false;
        }
        
        if (name == null || name.length() > 32) {
            return false;
        }
        
        // Rename preset
        var preset = this.getGemPreset(index);
        preset.setName(name);
        
        // Update to database
        this.save();
        
        // Success
        return true;
    }
    
    public CharacterGem getGemFromPreset(CharacterGemPreset preset, int slotId) {
        // Get gem index
        int gemIndex = preset.getGemIndex(slotId);
        
        if (gemIndex < 0) {
            return null;
        }
        
        // Get gem slot
        var slot = this.getGemSlot(slotId);
        
        if (slot == null) {
            return null;
        }
        
        // Get gem from the slot using preset index
        return slot.getGem(gemIndex);
    }
    
    public CharacterGem getGemFromSlot(int slotId, int gemIndex) {
        // Check if gem slot exists
        if (!this.hasGemSlot(slotId)) {
            return null;
        }
        
        // Get gem from gem slot
        var slot = this.getGemSlot(slotId);
        var gem = slot.getGem(gemIndex);
        
        return gem;
    }
    
    public boolean equipGem(int presetIndex, int slotId, int gemIndex) {
        // Sanity check
        if (presetIndex < 0 || presetIndex >= GameConstants.CHARACTER_MAX_GEM_PRESETS) {
            return false;
        }
        
        // Get preset
        var preset = this.getGemPreset(presetIndex);
        
        // Set gem index in preset
        boolean success = preset.setGemIndex(slotId, gemIndex);
        
        // Save if successful
        if (success) {
            this.save();
        }
        
        return success;
    }
    
    public boolean hasGemSlot(int slotId) {
        // Calculate index from slot id
        int index = slotId - 1;
        
        // Sanity check
        if (index < 0 || index >= this.getGemSlots().length) {
            return false;
        }
        
        return this.gemSlots[index] != null;
    }
    
    public CharacterGemSlot getGemSlot(int slotId) {
        // Calculate index from slot id
        int index = slotId - 1;
        
        // Sanity check
        if (index < 0 || index >= this.getGemSlots().length) {
            return null;
        }
        
        // Create gem slot object if it doesnt exist
        if (this.gemSlots[index] == null) {
            this.gemSlots[index] = new CharacterGemSlot(slotId);
        }
        
        return this.gemSlots[index];
    }
    
    public boolean lockGem(int slotId, int gemIndex, boolean lock) {
        // Get gem from slot
        var gem = this.getGemFromSlot(slotId, gemIndex);
        if (gem == null) return false;
        
        // Lock
        gem.setLocked(lock);
        
        // Save to database
        this.save();
        
        // Success
        return true;
    }

    public synchronized PlayerChangeInfo generateGem(int slotId) throws NebulaException {
        // Get gem slot
        var slot = this.getGemSlot(slotId);
        if (slot == null) {
            throw new NebulaException(ErrorCode.SERVER_ERROR, "Emblem slot doesn't exist");
        }
        
        // Skip if slot is full
        if (slot.isFull()) {
            throw new NebulaException(ErrorCode.SERVER_ERROR, "Emblem slots are full");
        }
        
        // Get gem data
        var gemData = this.getData().getCharGemData(slotId);
        var gemControl = GameData.getCharGemSlotControlDataTable().get(slotId);
        
        if (gemControl == null) {
            throw new NebulaException(ErrorCode.SERVER_ERROR, "Emblem slot data doesn't exist");
        }
        
        // Check character level
        if (this.getLevel() < gemControl.getUnlockLevel()) {
            throw new NebulaException(ErrorCode.SERVER_ERROR, "Trekker needs to be at least level " + gemControl.getUnlockLevel());
        }
        
        // Make sure the player has the materials to craft the emblem
        if (!getPlayer().getInventory().hasItem(gemData.getGenerateCostTid(), gemControl.getGeneratenCostQty())) {
            throw new NebulaException(ErrorCode.INSUFFICIENT_RESOURCES);
        }
        
        // Generate attributes and create gem
        var attributes = gemControl.generateAttributes(this);
        var gem = new CharacterGem(attributes);
        
        // Add gem to slot
        slot.getGems().add(gem);
        
        // Save to database
        this.save();
        
        // Consume materials
        var change = getPlayer().getInventory().removeItem(gemData.getGenerateCostTid(), gemControl.getGeneratenCostQty());
        
        // Set change info extra info
        change.setExtraData(gem);
        
        // Success
        return change;
    }
    
    @SuppressWarnings("deprecation")
    public synchronized PlayerChangeInfo refreshGem(int slotId, int gemIndex, RepeatedInt lockedAttributes) throws NebulaException {
        // Get gem from slot
        var gem = this.getGemFromSlot(slotId, gemIndex);
        if (gem == null) {
            throw new NebulaException(ErrorCode.GEM_NOT_EXIST);
        }
        
        // Get gem data
        var gemData = this.getData().getCharGemData(slotId);
        var gemControl = GameData.getCharGemSlotControlDataTable().get(slotId);
        
        if (gemControl == null) {
            throw new NebulaException(ErrorCode.SERVER_ERROR, "Emblem slot data doesn't exist");
        }
        
        // Check character level
        if (this.getLevel() < gemControl.getUnlockLevel()) {
            throw new NebulaException(ErrorCode.SERVER_ERROR, "Trekker needs to be at least level " + gemControl.getUnlockLevel());
        }
        
        // Get locked attributes
        if (lockedAttributes.length() > gemControl.getLockableNum()) {
            throw new NebulaException(ErrorCode.SERVER_ERROR, "You can only lock up to " + gemControl.getLockableNum() + " attributes");
        }
        
        // Calculate the materials we need
        var materials = new ItemParamMap();
        materials.add(gemData.getRefreshCostTid(), gemControl.getRefreshCostQty());
        materials.add(gemControl.getLockItemTid(), gemControl.getLockItemQty() * lockedAttributes.length());
        
        // Make sure the player has the materials to craft the emblem
        if (!getPlayer().getInventory().hasItems(materials)) {
            return null;
        }
        
        // Create base list of attributes
        var list = new CustomIntArray();
        var locked = new IntOpenHashSet();
        
        // Add locked attributes to list
        if (lockedAttributes.length() != 0) {
            lockedAttributes.forEach(locked::add);
            
            for (int i = 0; i < gem.getAttributes().length; i++) {
                int attr = gem.getAttributes()[i];
                
                if (locked.contains(attr)) {
                    list.add(i, attr);
                }
            }
        }
        
        // Generate attributes and create gem
        var attributes = gemControl.generateAttributes(this, list);
        gem.setNewAttributes(attributes, locked);
        
        // Save to database
        this.save();
        
        // Consume materials
        var change = getPlayer().getInventory().removeItems(materials);
        
        // Set change info extra info
        change.setExtraData(gem);
        
        // Success
        return change;
    }
    
    public boolean replaceGemAttributes(int slotId, int gemIndex) {
        // Get gem from slot
        var gem = this.getGemFromSlot(slotId, gemIndex);
        if (gem == null) return false;
        
        // Replace attributes with altered ones
        boolean success = gem.replaceAttributes();
        
        // Save to database
        if (success) {
            this.save();
        }
        
        // Success
        return success;
    }
    
    public PlayerChangeInfo overlockGem(int slotId, int gemIndex, int attrIndex) {
        // Get gem from slot
        var gem = this.getGemFromSlot(slotId, gemIndex);
        if (gem == null) return null;
        
        // Sanity check attr index
        if (attrIndex < 0 || attrIndex >= gem.getAttributes().length) {
            return null;
        }
        
        // Get total overlock count
        int count = gem.getOverlockCount();
        
        if (count >= GameConstants.CHARACTER_MAX_OVERLOCK_COUNT) {
            return null;
        }
        
        // Get gem data
        var gemData = this.getData().getCharGemData(slotId);
        var gemControl = GameData.getCharGemSlotControlDataTable().get(slotId);
        
        if (gemControl == null) {
            return null;
        }
        
        // Calculate the materials we need
        var materials = new ItemParamMap();
        materials.add(gemData.getOverlockCostTid(), gemControl.getOverlockCostQty());
        materials.add(GameConstants.GOLD_ITEM_ID, gemControl.getOverlockDoraCostQty());
        
        // Make sure the player has the materials to craft the emblem
        if (!getPlayer().getInventory().hasItems(materials)) {
            return null;
        }
        
        // Get attribute
        int attrId = gem.getAttributes()[attrIndex];
        var attr = GameData.getCharGemAttrValueDataTable().get(attrId);
        
        if (attr == null) {
            return null;
        }
        
        // Check if we can upgrade
        if (gem.getOverlock()[attrIndex] >= attr.getOverlockCount()) {
            return null;
        }
        
        // Upgrade overlock
        gem.getOverlock()[attrIndex]++;
        
        // Consume materials
        var change = getPlayer().getInventory().removeItems(materials);
        
        // Save
        this.save();
        
        // Success
        return change;
    }
    
    public PlayerChangeInfo revertOverlockGem(int slotId, int gemIndex, int attrIndex) {
        // Get gem from slot
        var gem = this.getGemFromSlot(slotId, gemIndex);
        if (gem == null) return null;
        
        // Sanity check attr index
        if (attrIndex < 0 || attrIndex >= gem.getAttributes().length) {
            return null;
        }
        
        // Check if we can revert
        if (gem.getOverlock()[attrIndex] <= 0) {
            return null;
        }
        
        // Revert overlock
        gem.getOverlock()[attrIndex]--;
        
        // Save
        this.save();
        
        // Success
        return new PlayerChangeInfo();
    }
    
    // Potential book
    
    public Int2IntMap getSeenPotentials() {
        if (this.seenPotentials == null) {
            this.seenPotentials = new Int2IntOpenHashMap();
        }
        
        return this.seenPotentials;
    }
    
    public int getSeenPotentialLevel(int potentialId) {
        return this.getSeenPotentials().getOrDefault(potentialId, 0);
    }
    
    public boolean hasSeenPotential(int potentialId) {
        return this.getSeenPotentials().containsKey(potentialId);
    }
    
    public boolean setSeenPotential(int potentialId, int newLevel) {
        // Make sure potential is owned by this character
        int charId = (potentialId / 100) % 1000;
        if (charId != this.getCharId()) {
            return false;
        }
        
        // Check if we already have an equal or higher level
        int curLevel = this.getSeenPotentialLevel(potentialId);
        
        // Skip if new level is lower than current recorded level
        if (newLevel <= curLevel) {
            return false;
        }
        
        // Set the max seen level
        this.getSeenPotentials().put(potentialId, newLevel);
        
        // Success
        return true;
    }
    
    public int getTotalSeenPotentials() {
        return this.getSeenPotentials().size();
    }
    
    public IntSet getReceivedPotentialRewards() {
        if (this.receivedPotentialRewards == null) {
            this.receivedPotentialRewards = new IntOpenHashSet();
        }
        
        return this.receivedPotentialRewards;
    }
    
    /**
     * Marks this character's claimable potential book rewards as received.
     * @param receivedIds List to add the claimed reward ids to
     * @return The claimed rewards
     */
    protected ItemParamMap collectPotentialBookRewards(IntList receivedIds) {
        var rewards = new ItemParamMap();
        int potentials = this.getTotalSeenPotentials();
        
        for (var reward : this.getData().getPotentialBookRewards().values()) {
            // Skip if reward is already claimed
            if (this.getReceivedPotentialRewards().contains(reward.getId())) {
                continue;
            }
            
            // Check if we meet criteria for claiming the reward
            if (potentials < reward.getRequiredPotentials()) {
                continue;
            }
            
            // Mark as received
            this.getReceivedPotentialRewards().add(reward.getId());
            
            // Add to rewards
            rewards.add(reward.getItemId(), reward.getItemQty());
            
            // Mark as received
            receivedIds.add(reward.getId());
        }
        
        return rewards;
    }
    
    public PlayerChangeInfo claimPotentialBookRewards() {
        var received = new IntArrayList();
        var rewards = this.collectPotentialBookRewards(received);
        
        if (rewards.isEmpty()) {
            return null;
        }
        
        // Add rewards
        var change = this.getPlayer().getInventory().addItems(rewards);
        change.setExtraData(received);
        
        // Save to db
        this.save();
        
        // Success
        return change;
    }
    
    public boolean hasPendingPotentialBookRewards() {
        int potentials = this.getTotalSeenPotentials();
        
        for (var reward : this.getData().getPotentialBookRewards().values()) {
            // Skip if reward is already claimed
            if (this.getReceivedPotentialRewards().contains(reward.getId())) {
                continue;
            }
            
            // Check if we meet criteria for claiming the reward
            if (potentials >= reward.getRequiredPotentials()) {
                return true;
            }
        }
        
        return false;
    }
    
    // Proto
    
    public Char toProto() {
        var proto = Char.newInstance()
                .setTid(this.getCharId())
                .setLevel(this.getLevel())
                .setSkin(this.getSkin())
                .setAdvance(this.getAdvance())
                .setIsFavorite(this.isFavorite())
                .setAffinityLevel(this.getAffinityLevel())
                .setAffinityExp(this.getAffinityExp())
                .setTalentNodes(this.getTalents().toByteArray())
                .addAllSkillLvs(this.getSkills())
                .setCreateTime(this.getCreateTime());

        // Encode gem presets
        var gemPresets = proto.getMutableCharGemPresets()
                .setInUsePresetIndex(this.getGemPresetIndex())
                .getMutableCharGemPresets();
        
        for (int i = 0; i < GameConstants.CHARACTER_MAX_GEM_PRESETS; i++) {
            CharGemPreset info = null;
                    
            if (this.hasGemPreset(i)) {
                info = getGemPresets().get(i).toProto();
            } else {
                info = CharGemPreset.newInstance()
                        .addAllSlotGem(-1, -1, -1);
            }
            
            gemPresets.add(info);
        }
        
        // Encode gems
        for (int i = 1; i <= GameConstants.CHARACTER_MAX_GEM_SLOTS; i++) {
            if (this.hasGemSlot(i)) {
                var slot = this.getGemSlot(i);
                proto.addCharGemSlots(slot.toProto());
            } else {
                proto.addCharGemSlots(CharGemSlot.newInstance().setId(i));
            }
        }
        
        // Affinity quests
        proto.getMutableAffinityQuests();
        
        // Encode plots
        if (this.getPlots() != null) {
            this.getPlots().forEach(proto::addPlots);
        }
        
        // Encode archives
        if (this.getArchives() != null) {
            this.getArchives().forEach(proto::addArchiveRewardIds);
        }
        
        // Finish
        return proto;
    }
    
    public StarTowerChar toStarTowerProto() {
        var proto = StarTowerChar.newInstance()
                .setId(this.getCharId())
                .setAdvance(this.getAdvance())
                .setLevel(this.getLevel())
                .setAffinityLevel(this.getAffinityLevel())
                .setTalentNodes(this.getTalents().toByteArray())
                .addAllSkillLvs(this.getSkills());
        
        // Encode gems
        var preset = this.getCurrentGemPreset();
        
        for (int i = 1; i <= preset.getLength(); i++) {
            var gem = this.getGemFromPreset(preset, i);
            var info = StarTowerCharGem.newInstance()
                    .setSlotId(i);
            
            if (gem != null) {
                info.addAllAttributes(gem.getAttributes());
                info.addAllOverlockCount(gem.getOverlock());
            } else {
                info.addAllAttributes(new int[4]);
                info.addAllOverlockCount(new int[4]);
            }
            
            proto.addGems(info);
        }
        
        return proto;
    }
    
    public AffinityInfo getAffinityProto() {
        var proto = AffinityInfo.newInstance()
                .setCharId(this.getCharId())
                .setAffinityLevel(this.getAffinityLevel())
                .setAffinityExp(this.getAffinityExp());
        
        return proto;
    }
    
    // Database fix
    
    @PreLoad
    public void preLoad(Document doc) {
        var talents = doc.get("talents");
        if (talents != null && talents.getClass() == Binary.class) {
            doc.remove("talents");
            this.talents = new Bitset();
        }
    }
    
    @PostLoad
    public void postLoad() {
        if (this.gemSlots == null) {
            // Create gem slots array if it didn't exist
            this.gemSlots = new CharacterGemSlot[GameConstants.CHARACTER_MAX_GEM_SLOTS];
        }
        
        if (this.gemPresets == null) {
            // Create gem presets list if it didn't exist
            this.gemPresets = new ArrayList<>();
        }
    }
}
