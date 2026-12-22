package emu.nebula.game.character;

import java.util.ArrayList;
import java.util.Comparator;

import org.bson.types.ObjectId;

import dev.morphia.annotations.Entity;
import dev.morphia.annotations.Id;
import dev.morphia.annotations.Indexed;
import emu.nebula.GameConstants;
import emu.nebula.Nebula;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.DiscDef;
import emu.nebula.data.resources.DiscItemExpDef;
import emu.nebula.data.resources.DiscPromoteLimitDef;
import emu.nebula.data.resources.SubNoteSkillPromoteGroupDef;
import emu.nebula.database.GameDatabaseObject;
import emu.nebula.game.achievement.AchievementCondition;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.player.Player;
import emu.nebula.game.player.PlayerChangeInfo;
import emu.nebula.game.quest.QuestCondition;
import emu.nebula.proto.Public.Disc;
import emu.nebula.proto.PublicStarTower.StarTowerDisc;

import lombok.Getter;

@Getter
@Entity(value = "discs", useDiscriminator = false)
public class GameDisc implements GameDatabaseObject {
    @Id 
    private ObjectId uid;
    @Indexed
    private int playerUid;
    
    private transient DiscDef data;
    private transient Player player;
    
    private int discId;
    private int level;
    private int exp;
    private int phase;
    private int star;
    
    private boolean read;
    private boolean avg;
    
    private long createTime;
    
    @Deprecated // Morphia only!
    public GameDisc() {
        
    }
    
    public GameDisc(Player player, int discId) {
        this(player, GameData.getDiscDataTable().get(discId));
    }
    
    public GameDisc(Player player, DiscDef data) {
        this.player = player;
        this.playerUid = player.getUid();
        this.data = data;
        this.discId = data.getId();
        this.level = 1;
        this.createTime = Nebula.getCurrentServerTime();
    }
    
    public void setPlayer(Player player) {
        this.player = player;
    }
    
    public void setData(DiscDef data) {
        if (this.data == null && data.getId() == this.getDiscId()) {
            this.data = data;
        }
    }
    
    public boolean isMaster() {
        return GameData.getItemDataTable().get(this.getDiscId()).getRarity() == 1;
    }
    
    public void setLevel(int level) {
        this.level = level;
    }
    
    public void setPhase(int phase) {
        this.phase = phase;
    }
    
    public void setStar(int star) {
        this.star = star;
    }
    
    public SubNoteSkillPromoteGroupDef getSubNoteSkillDef() {
        int id = (this.getData().getSubNoteSkillGroupId() * 100) + this.getPhase();
        return GameData.getSubNoteSkillPromoteGroupDataTable().get(id);
    }
    
    public int getMaxGainableExp() {
        if (this.getLevel() >= this.getMaxLevel()) {
            return 0;
        }
        
        int maxLevel = this.getMaxLevel();
        int max = 0;
        
        for (int i = this.getLevel() + 1; i <= maxLevel; i++) {
            int dataId = (this.getData().getStrengthenGroupId() * 1000) + i;
            var data = GameData.getDiscStrengthenDataTable().get(dataId);
            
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
        
        int dataId = (this.getData().getStrengthenGroupId() * 1000) + (this.level + 1);
        var data = GameData.getDiscStrengthenDataTable().get(dataId);
        return data != null ? data.getExp() : 0;
    }

    public int getMaxLevel() {
        return 10 + (this.getPhase() * 10);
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
            this.getPlayer().trigger(QuestCondition.DiscStrengthenTotal, this.level - oldLevel);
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
            var data = GameData.getDiscItemExpDataTable().get(entry.getIntKey());
            if (data == null) return null;
            
            exp += data.getExp() * entry.getIntValue();
        }
        
        // Clamp exp gain
        exp = Math.min(this.getMaxGainableExp(), exp);
        
        // Calculate gold required
        params.add(GameConstants.GOLD_ITEM_ID, (int) Math.ceil(exp * 0.25D));
        
        // Verify that the player has the items
        if (!this.getPlayer().getInventory().hasItems(params)) {
            return null;
        }
        
        // Create change info
        var change = new PlayerChangeInfo();
        
        // Remove items
        this.getPlayer().getInventory().removeItems(params, change);
        
        // Add exp
        this.addExp(exp);
        
        // Success
        return change.setSuccess(true);
    }
    
    private DiscPromoteLimitDef getPromoteLimit(int phase) {
        int rarity = GameData.getItemDataTable().get(this.getDiscId()).getRarity();
        
        for (var limit : GameData.getDiscPromoteLimitDataTable()) {
            if (limit.getRarity() == rarity && limit.getPhase() == phase) {
                return limit;
            }
        }
        
        return null;
    }
    
    private int getWorldClassMaxPhase() {
        int maxPhase = this.getPhase();
        int worldClass = this.getPlayer().getLevel();
        
        while (true) {
            var limit = this.getPromoteLimit(maxPhase + 1);
            
            if (limit == null || worldClass < limit.getWorldClassLimit()) {
                return maxPhase;
            }
            
            maxPhase++;
        }
    }
    
    public PlayerChangeInfo promote() {
        // Make sure the player's world class allows this promotion
        var limit = this.getPromoteLimit(this.getPhase() + 1);
        
        if (limit == null || this.getPlayer().getLevel() < limit.getWorldClassLimit()) {
            return null;
        }
        
        // Get promote data
        int phaseId = (this.getData().getPromoteGroupId() * 1000) + (this.phase + 1);
        var data = GameData.getDiscPromoteDataTable().get(phaseId);
        
        if (data == null) {
            return null;
        }
        
        // Verify that the player has the items
        if (!this.getPlayer().getInventory().hasItems(data.getMaterials())) {
            return null;
        }
        
        // Remove items
        var change = this.getPlayer().getInventory().removeItems(data.getMaterials(), null);
        
        // Add phase level
        this.phase++;
        
        // Save to database
        this.save();
        
        // Trigger quest/achievement
        this.getPlayer().trigger(AchievementCondition.DiscPromoteTotal, 1);
        
        // Success
        return change.setSuccess(true);
    }
    
    public PlayerChangeInfo promoteAuto(ItemParamMap params) {
        // Get the highest phase the player's world class allows
        int targetPhase = this.getWorldClassMaxPhase();
        
        if (targetPhase <= this.getPhase()) {
            return null;
        }
        
        // Collect the exp item types, cheapest first so that as little exp as possible is wasted
        var expItems = new ArrayList<DiscItemExpDef>();
        
        for (var entry : params.entries()) {
            var data = GameData.getDiscItemExpDataTable().get(entry.getIntKey());
            if (data == null) return null;
            
            expItems.add(data);
        }
        
        expItems.sort(Comparator.comparingInt(DiscItemExpDef::getExp));
        
        // Verify that the player has the items
        if (!this.getPlayer().getInventory().hasItems(params)) {
            return null;
        }
        
        // Amounts left to use of each exp item
        var remaining = params.clone();
        
        // Track everything we consume
        var change = new PlayerChangeInfo();
        int startPhase = this.getPhase();
        
        // Exp taken from items but not applied yet, and the next item type to take
        int expPool = 0;
        int expIndex = 0;
        
        while (this.getPhase() < targetPhase) {
            // Level up to this phase's level cap
            int needed = this.getMaxGainableExp();
            
            if (needed > 0) {
                // Calculate the gold required
                int gold = (int) Math.ceil(needed * 0.25D);
                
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
                    expPool += item.getExp();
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
            
            // Promote
            var promoteChange = this.promote();
            if (promoteChange == null) break;
            
            change.add(promoteChange);
        }
        
        // Fail if nothing happened
        if (this.getPhase() == startPhase && change.isEmpty()) {
            return null;
        }
        
        // Success
        return change.setSuccess(true);
    }
    
    public PlayerChangeInfo limitBreak(int count) {
        // Sanity check
        if (count <= 0) {
            return null;
        }
        
        // Create params with limit break items
        var materials = new ItemParamMap();
        materials.add(this.getData().getTransformItemId(), count);
        
        // Verify that the player has the items
        if (!this.getPlayer().getInventory().hasItems(materials)) {
            return null;
        }
        
        // Remove items
        var change = this.getPlayer().getInventory().removeItems(materials, null);
        
        // Cache old star value
        int old = this.star;
        
        // Add star
        this.star = Math.min(this.star + count, 5);
        
        // Save to database if star count changed
        if (this.star != old) {
            this.save();
        }
        
        // Success
        return change.setSuccess(true);
    }
    
    public PlayerChangeInfo receiveReadReward(int readType) {
        // Sanity check
        if (readType == 1) {
            if (this.isRead()) {
                return null;
            }
        } else if (readType == 2) {
            if (this.isAvg()) {
                return null;
            }
        } else {
            return null;
        }
        
        // Create change info
        var change = new PlayerChangeInfo();
        
        // Add reward
        if (this.getData().getReadReward() != null) {
            int id = getData().getReadReward()[0];
            int count = getData().getReadReward()[1];
            
            this.getPlayer().getInventory().addItem(id, count, change);
        }
        
        // Set flag
        if (readType == 1) {
            this.read = true;
        } else if (readType == 2) {
            this.avg = true;
        }
        
        // Save to database
        this.save();
        
        // Success
        return change;
    }
    
    // Proto
    
    public Disc toProto() {
        var proto = Disc.newInstance()
                .setId(this.getDiscId())
                .setLevel(this.getLevel())
                .setExp(this.getExp())
                .setPhase(this.getPhase())
                .setStar(this.getStar())
                .setRead(this.isRead())
                .setAvg(this.isAvg())
                .setCreateTime(this.getCreateTime());
        
        return proto;
    }
    
    public StarTowerDisc toStarTowerProto() {
        var proto = StarTowerDisc.newInstance()
                .setId(this.getDiscId())
                .setLevel(this.getLevel())
                .setPhase(this.getPhase())
                .setStar(this.getStar());
        
        return proto;
    }
}
