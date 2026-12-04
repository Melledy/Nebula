package emu.nebula.game.activity.type;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import dev.morphia.annotations.Entity;

import emu.nebula.GameConstants;
import emu.nebula.Nebula;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.ActivityDef;
import emu.nebula.data.resources.JointDrillControlDef;
import emu.nebula.game.activity.ActivityManager;
import emu.nebula.game.activity.GameActivity;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.jointdrill.JointDrillBuild;
import emu.nebula.game.jointdrill.JointDrillLevelData;
import emu.nebula.game.jointdrill.JointDrillQuest;
import emu.nebula.game.jointdrill.JointDrillRankEntry;
import emu.nebula.game.jointdrill.JointDrillScore;
import emu.nebula.game.player.PlayerChangeInfo;
import emu.nebula.game.tower.StarTowerBuild;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityDetail.ActivityMsg;
import emu.nebula.proto.PublicJointDrill;
import emu.nebula.proto.PublicJointDrill.JointDrillBossHp;
import emu.nebula.proto.PublicJointDrill.JointDrillChar;
import emu.nebula.proto.PublicJointDrill.JointDrillTeam;

import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2LongMap;

import lombok.Getter;

import us.hebi.quickbuf.RepeatedMessage;

@Getter
@Entity
public class JointDrillActivity extends GameActivity {
    private Int2IntMap passedLevels;
    private int totalScore;
    private Map<Integer, JointDrillQuest> quests;
    
    // Current run
    private transient JointDrillControlDef control;
    private transient JointDrillLevelData level;
    private transient StarTowerBuild build;
    private transient boolean simulate;
    private transient long runStartTime;

    // Current run state reported by the client
    private transient int floor;
    private transient long bossHp;
    private transient long bossHpMax;
    private transient Int2LongMap bossHps;
    private transient Int2LongMap bossHpMaxes;
    private transient byte[] record;

    // Pre-squad snapshot restored on retreat
    private transient int snapshotFloor;
    private transient long snapshotBossHp;
    private transient long snapshotBossHpMax;
    private transient Int2LongMap snapshotBossHps;
    private transient Int2LongMap snapshotBossHpMaxes;
    private transient byte[] snapshotRecord;

    // Last synced values for the current squad, used if game_over arrives without payload
    private transient int lastTime;
    private transient int lastDamage;
    
    private transient List<JointDrillBuild> teams;
    
    // Ranking
    private transient boolean checkedDatabase;
    private transient JointDrillRankEntry ranking;
    
    @Deprecated // Morphia only
    public JointDrillActivity() {
        this.teams = new ArrayList<>();
    }
    
    public JointDrillActivity(ActivityManager manager, ActivityDef data) {
        super(manager, data);

        this.teams = new ArrayList<>();
        
        // Give the player starting amount of tickets
        int tickets = this.getPlayer().getInventory().getResourceCount(GameConstants.JOINT_DRILL_TICKET_ID);
        if (tickets < 3) {
            this.getPlayer().getInventory().addItem(GameConstants.JOINT_DRILL_TICKET_ID, 3 - tickets);
        }
    }
    
    public Int2IntMap getPassedLevels() {
        if (this.passedLevels == null) {
            this.passedLevels = new Int2IntOpenHashMap();
        }
        
        return this.passedLevels;
    }
    
    public Map<Integer, JointDrillQuest> getQuests() {
        if (this.quests == null) {
            var map = new HashMap<Integer, JointDrillQuest>();
            var control = this.getControl();

            if (control != null) {
                for (var data : GameData.getJointDrillQuestDataTable().values()) {
                    if (data.getGroupId() != control.getDrillQuestGroupId()) {
                        continue;
                    }

                    var quest = new JointDrillQuest(data);
                    map.put(quest.getId(), quest);
                }
            }

            this.quests = map;
        }

        return this.quests;
    }

    // Season

    public JointDrillControlDef getControl() {
        if (this.control == null) {
            this.control = GameData.getJointDrillControlDataTable().get(this.getId());
        }

        return this.control;
    }

    public boolean isForceOpen() {
        return Nebula.getConfig().getServerOptions().isFinaleEchoingForceOpen();
    }

    public boolean isUnlockAll() {
        return Nebula.getConfig().getServerOptions().isFinaleEchoingUnlockAll();
    }

    @Override
    public long getStartTime() {
        // Keep well past DrillStartTime (1 day) so the client immediately treats the event as open
        if (this.isForceOpen()) {
            return Nebula.getCurrentServerTime() - TimeUnit.DAYS.toSeconds(2);
        }

        var data = this.getData();

        if (data == null || data.getStartTimeSec() <= 0) {
            return Nebula.getCurrentServerTime() - TimeUnit.DAYS.toSeconds(2);
        }

        return data.getStartTimeSec();
    }

    @Override
    public long getEndTime() {
        if (this.isForceOpen()) {
            return Nebula.getCurrentServerTime() + TimeUnit.DAYS.toSeconds(30);
        }

        var data = this.getData();

        if (data != null && data.getEndTimeSec() > 0) {
            return data.getEndTimeSec();
        }

        long challengeEnd = Nebula.getGameContext().getJointDrillModule().getChallengeEnd(this.getId());

        if (challengeEnd > 0) {
            return challengeEnd;
        }

        return Nebula.getCurrentServerTime() + TimeUnit.DAYS.toSeconds(30);
    }

    public boolean isChallengeOpen() {
        if (this.isForceOpen()) {
            return true;
        }

        long now = Nebula.getCurrentServerTime();
        long start = Nebula.getGameContext().getJointDrillModule().getChallengeStart(this.getId());
        long end = Nebula.getGameContext().getJointDrillModule().getChallengeEnd(this.getId());

        if (start <= 0 || end <= 0) {
            return now >= this.getStartTime() && now < this.getEndTime();
        }

        return now >= start && now < end;
    }

    public boolean isActivityOpen() {
        if (this.isForceOpen()) {
            return true;
        }

        long now = Nebula.getCurrentServerTime();

        return now >= this.getStartTime() && now < this.getEndTime();
    }

    // Levels

    private boolean inSeasonGroup(JointDrillLevelData level) {
        var control = this.getControl();

        return control == null || control.getDrillLevelGroupId() == level.getDrillLevelGroupId();
    }

    public List<Integer> getLevelIds() {
        var ids = new ArrayList<Integer>();
        var control = this.getControl();

        if (control != null && control.isMode2()) {
            for (var def : GameData.getJointDrill2LevelDataTable().values()) {
                if (this.inSeasonGroup(def)) {
                    ids.add(def.getId());
                }
            }
        } else {
            for (var def : GameData.getJointDrillLevelDataTable().values()) {
                if (this.inSeasonGroup(def)) {
                    ids.add(def.getId());
                }
            }
        }

        ids.sort(null);

        return ids;
    }

    public JointDrillLevelData getLevelData(int levelId) {
        var control = this.getControl();

        if (control != null && control.isMode2()) {
            var mode2 = GameData.getJointDrill2LevelDataTable().get(levelId);
            return mode2 != null && this.inSeasonGroup(mode2) ? mode2 : null;
        }

        var mode1 = GameData.getJointDrillLevelDataTable().get(levelId);
        return mode1 != null && this.inSeasonGroup(mode1) ? mode1 : null;
    }

    private long getTotalBossHp() {
        if (this.bossHpMaxes != null && !this.bossHpMaxes.isEmpty()) {
            long total = 0;

            for (long hp : this.bossHpMaxes.values()) {
                total += Math.max(hp, 0);
            }

            return total;
        }

        return Math.max(this.bossHpMax, 0);
    }

    private long getDealtBossHp() {
        if (this.bossHpMaxes != null && !this.bossHpMaxes.isEmpty()) {
            long total = 0;
            long remaining = 0;

            for (var entry : this.bossHpMaxes.int2LongEntrySet()) {
                long max = Math.max(entry.getLongValue(), 0);
                long cur = this.bossHps != null ? this.bossHps.getOrDefault(entry.getIntKey(), max) : max;

                total += max;
                remaining += Math.clamp(cur, 0, max);
            }

            return Math.max(total - remaining, 0);
        }

        if (this.bossHpMax > 0) {
            return Math.max(this.bossHpMax - Math.clamp(this.bossHp, 0, this.bossHpMax), 0);
        }

        return 0;
    }

    private void captureSnapshot() {
        this.snapshotFloor = this.floor;
        this.snapshotBossHp = this.bossHp;
        this.snapshotBossHpMax = this.bossHpMax;
        this.snapshotBossHps = this.bossHps != null ? new Int2LongLinkedOpenHashMap(this.bossHps) : null;
        this.snapshotBossHpMaxes = this.bossHpMaxes != null ? new Int2LongLinkedOpenHashMap(this.bossHpMaxes) : null;
        this.snapshotRecord = this.record != null ? this.record.clone() : null;
    }
    
    public void reset() {
        this.level = null;
        this.build = null;
        this.simulate = false;
        this.runStartTime = 0;
        this.teams.clear();

        this.floor = 0;
        this.bossHp = 0;
        this.bossHpMax = 0;
        this.bossHps = null;
        this.bossHpMaxes = null;
        this.record = null;

        this.snapshotFloor = 0;
        this.snapshotBossHp = 0;
        this.snapshotBossHpMax = 0;
        this.snapshotBossHps = null;
        this.snapshotBossHpMaxes = null;
        this.snapshotRecord = null;

        this.lastTime = 0;
        this.lastDamage = 0;
    }
    
    // Joint drill
    
    public JointDrillRankEntry getRankEntry() {
        if (this.ranking == null && !this.checkedDatabase) {
            this.ranking = Nebula.getGameDatabase().getObjectByUid(JointDrillRankEntry.class, this.getPlayer().getUid());
            this.checkedDatabase = true;
        }
        
        return this.ranking;
    }

    public synchronized boolean inProgress() {
        return this.level != null;
    }
    
    public synchronized PlayerChangeInfo apply(int levelId, long buildId, boolean simulate, long bossHp, long bossHpMax) {
        // Cannot start a new run while one is already active
        if (this.inProgress()) {
            return null;
        }

        // Get level and record used
        var level = this.getLevelData(levelId);
        var build = this.getPlayer().getStarTowerManager().getBuildById(buildId);
        
        if (level == null || build == null) {
            return null;
        }
        
        if (!this.isChallengeOpen()) {
            return null;
        }

        // Previous level must be cleared, unless simulated or unlock-all is enabled
        if (!simulate && !this.isUnlockAll() && level.getPreLevelId() > 0 && !this.getPassedLevels().containsKey(level.getPreLevelId())) {
            return null;
        }

        PlayerChangeInfo change;

        // Consume ticket if not simulated
        if (!simulate) {
            if (!this.getPlayer().getInventory().hasItem(GameConstants.JOINT_DRILL_TICKET_ID, 1)) {
                return null;
            }

            change = this.getPlayer().getInventory().removeItem(GameConstants.JOINT_DRILL_TICKET_ID, 1);
        } else {
            change = new PlayerChangeInfo();
        }
        
        // Set run metadata
        this.level = level;
        this.build = build;
        this.simulate = simulate;
        this.runStartTime = Nebula.getCurrentServerTime();
        this.teams.clear();
        
        // Set run state (floor is 1-based BattleLvs index, not FloorId)
        this.floor = 1;
        this.bossHp = Math.max(bossHp, 0);
        this.bossHpMax = Math.max(bossHpMax, 0);
        this.bossHps = null;
        this.bossHpMaxes = null;
        this.record = null;
        this.lastTime = 0;
        this.lastDamage = 0;

        this.captureSnapshot();

        return change;
    }
    
    public synchronized PlayerChangeInfo apply(
            int levelId,
            long buildId,
            boolean simulate,
            RepeatedMessage<JointDrillBossHp> bossHps,
            RepeatedMessage<JointDrillBossHp> bossHpMaxes
    ) {
        var change = this.apply(levelId, buildId, simulate, 0L, 0L);

        if (change == null) {
            return null;
        }

        this.bossHps = readBossHpMap(bossHps);
        this.bossHpMaxes = readBossHpMap(bossHpMaxes);

        this.captureSnapshot();

        return change;
    }

    public synchronized boolean syncState(int floor, long bossHp, long bossHpMax, int time, int damage, byte[] record) {
        if (!this.inProgress()) {
            return false;
        }

        if (floor > 0) {
            this.floor = floor;
        }

        this.bossHp = Math.max(bossHp, 0);

        if (bossHpMax > 0) {
            this.bossHpMax = bossHpMax;
        }

        this.storeRunState(time, damage, record);
        return true;
    }

    public synchronized boolean syncState(
            int floor,
            RepeatedMessage<JointDrillBossHp> bossHps,
            RepeatedMessage<JointDrillBossHp> bossHpMaxes,
            int time,
            int damage,
            byte[] record
    ) {
        if (!this.inProgress()) {
            return false;
        }

        if (floor > 0) {
            this.floor = floor;
        }

        if (bossHps != null && bossHps.length() > 0) {
            this.bossHps = readBossHpMap(bossHps);
        }

        if (bossHpMaxes != null && bossHpMaxes.length() > 0) {
            this.bossHpMaxes = readBossHpMap(bossHpMaxes);
        }

        this.storeRunState(time, damage, record);
        return true;
    }

    public synchronized boolean syncGiveUpState(
            int floor,
            RepeatedMessage<JointDrillBossHp> bossHps,
            int time,
            int damage,
            byte[] record
    ) {
        if (!this.inProgress()) {
            return false;
        }

        if (floor > 0) {
            this.floor = floor;
        }

        if (bossHps != null && bossHps.length() > 0) {
            if (this.bossHps == null) {
                this.bossHps = new Int2LongLinkedOpenHashMap();
            }

            for (int i = 0; i < bossHps.length(); i++) {
                var entry = bossHps.get(i);
                this.bossHps.put(entry.getId(), Math.max(entry.getHp(), 0));
            }
        }

        this.storeRunState(time, damage, record);
        return true;
    }

    private void storeRunState(int time, int damage, byte[] record) {
        this.lastTime = Math.max(time, 0);
        this.lastDamage = Math.max(damage, 0);

        if (record != null && record.length > 0) {
            this.record = record;
        }
    }

    public synchronized boolean retreat() {
        if (!this.inProgress()) {
            return false;
        }

        // Roll back to pre-squad snapshot and release the current build
        this.floor = this.snapshotFloor;
        this.bossHp = this.snapshotBossHp;
        this.bossHpMax = this.snapshotBossHpMax;
        this.bossHps = this.snapshotBossHps != null ? new Int2LongLinkedOpenHashMap(this.snapshotBossHps) : null;
        this.bossHpMaxes = this.snapshotBossHpMaxes != null ? new Int2LongLinkedOpenHashMap(this.snapshotBossHpMaxes) : null;
        this.record = this.snapshotRecord != null ? this.snapshotRecord.clone() : null;

        this.build = null;
        this.lastTime = 0;
        this.lastDamage = 0;

        return true;
    }

    public synchronized JointDrillScore settleLoss() {
        return this.settle(this.lastTime, this.lastDamage, false);
    }

    public synchronized JointDrillScore settle(int time, int damage, boolean win) {
        if (!this.inProgress()) {
            return null;
        }
        
        var level = this.getLevel();
        var score = new JointDrillScore();
        
        // Calculate score
        if (win) {
            score.calculateScore(level, time);
        } else {
            score.calculatePartialScore(level, this.getDealtBossHp(), this.getTotalBossHp());
        }
        
        // Add current squad if active
        if (this.getBuild() != null) {
            this.getTeams().add(new JointDrillBuild(this.getBuild(), time, damage));
        }
        
        // Only persist progress, ranking and rewards on real runs
        if (!this.isSimulate()) {
            boolean dirty = false;
            
            if (score.getTotal() > 0) {
                this.totalScore = (int) Math.min((long) this.totalScore + score.getTotal(), Integer.MAX_VALUE);
                dirty = true;
            }
            
            if (win) {
                boolean isFirstClear = !this.getPassedLevels().containsKey(level.getId());
                int currentScore = this.getPassedLevels().getOrDefault(level.getId(), 0);
                
                if (isFirstClear || score.getTotal() > currentScore) {
                    this.getPassedLevels().put(level.getId(), score.getTotal());
                    dirty = true;
                }

                // Update leaderboard ranking on new personal best
                if (!this.getTeams().isEmpty() && score.getTotal() > 0) {
                    var module = Nebula.getGameContext().getJointDrillModule();
                    var entry = this.getRankEntry();
                    int prevRankScore = (entry != null && entry.getActivityId() == this.getId()) ? entry.getScore() : 0;

                    if (score.getTotal() > prevRankScore) {
                        int oldRank = module.getRankPosition(this.getPlayer().getUid(), this.getId()).rank();

                        if (entry == null) {
                            entry = new JointDrillRankEntry(this.getPlayer(), this.getId());
                            this.ranking = entry;
                        }

                        entry.settle(this.getPlayer(), this.getTeams(), this.getId(), score.getTotal());
                        entry.save();
                        module.invalidateRanking();

                        int newRank = module.getRankPosition(this.getPlayer().getUid(), this.getId()).rank();
                        score.setOldRank(oldRank);
                        score.setNewRank(newRank);
                    }
                }

                // Grant clear rewards
                if (isFirstClear) {
                    score.getRewards().add(level.getFirstRewards().generate());
                }

                score.getRewards().add(level.getRewards().generate());
                this.getPlayer().getInventory().addItems(score.getRewards(), score.getChange());
            }

            if (dirty) {
                this.save();
            }
            
            if (score.getTotal() > 0) {
                this.notifyUnclaimedQuests();
            }
        }

        this.reset();
        
        return score;
    }
    
    public synchronized boolean continueDrill(long buildId) {
        if (!this.inProgress()) {
            return false;
        }
        
        int maxTeams = this.getLevel().getMaxBattleNum();
        if (maxTeams <= 0) {
            maxTeams = 3;
        }

        if (this.getTeams().size() >= maxTeams) {
            return false;
        }
        
        var build = this.getPlayer().getStarTowerManager().getBuildById(buildId);
        if (build == null) {
            return false;
        }
        
        // Each squad must use a distinct build with no overlapping characters
        for (var team : this.getTeams()) {
            if (team.getBuild() == null) {
                continue;
            }
        
            if (team.getBuild().getUid() == build.getUid()) {
                return false;
            }

            for (int charId : team.getBuild().getCharIds()) {
                for (int newCharId : build.getCharIds()) {
                    if (charId == newCharId) {
                        return false;
                    }
                }
            }
        }

        this.build = build;
        this.lastTime = 0;
        this.lastDamage = 0;
        this.captureSnapshot();
        
        return true;
    }
    
    public synchronized JointDrillScore giveup(int time, int damage) {
        if (!this.inProgress() || this.getBuild() == null) {
            return null;
        }
        
        var score = new JointDrillScore();
        score.calculatePartialScore(this.getLevel(), this.getDealtBossHp(), this.getTotalBossHp());
        
        this.getTeams().add(new JointDrillBuild(this.getBuild(), time, damage));
        this.build = null;
        this.captureSnapshot();
        
        return score;
    }
    
    public synchronized PlayerChangeInfo sweep(int levelId, int count) {
        if (!this.isChallengeOpen() || count <= 0) {
            return null;
        }
        
        if (!this.isUnlockAll() && !this.getPassedLevels().containsKey(levelId)) {
            return null;
        }
        
        if (!this.getPlayer().getInventory().hasItem(GameConstants.JOINT_DRILL_TICKET_ID, count)) {
            return null;
        }
        
        var level = this.getLevelData(levelId);
        if (level == null) {
            return null;
        }
        
        var change = new PlayerChangeInfo();
        var totalRewards = new ItemParamMap();
        var list = new ArrayList<ItemParamMap>();
        
        // Consume tickets
        this.getPlayer().getInventory().removeItem(GameConstants.JOINT_DRILL_TICKET_ID, count, change);
        
        // Generate rewards from sweep
        for (int i = 0; i < count; i++) {
            var rewards = level.getRewards().generate();
            totalRewards.add(rewards);
            list.add(rewards);
        }
        
        // Add rewards to player
        this.getPlayer().getInventory().addItems(totalRewards, change);

        // Accumulate sweep score based on best clear score for this level
        int bestScore = this.getPassedLevels().getOrDefault(levelId, 0);
        if (bestScore > 0) {
            this.totalScore = (int) Math.min((long) this.totalScore + (long) bestScore * count, Integer.MAX_VALUE);
            this.save();
            this.notifyUnclaimedQuests();
        }
        
        // Set reward list as extra data for change info
        change.setExtraData(list);
        
        return change;
    }

    // Quests

    public synchronized PlayerChangeInfo claimQuests() {
        if (!this.isActivityOpen()) {
            return null;
        }

        var claimable = new ArrayList<JointDrillQuest>();
        var totalRewards = new ItemParamMap();

        for (var quest : this.getQuests().values()) {
            if (quest.isClaimed() || !quest.isComplete(this.totalScore)) {
                continue;
            }

            var data = GameData.getJointDrillQuestDataTable().get(quest.getId());
            if (data == null) {
                continue;
            }

            claimable.add(quest);
            totalRewards.add(data.getRewards());
        }

        if (claimable.isEmpty()) {
            return null;
        }

        var change = this.getPlayer().getInventory().addItems(totalRewards);

        for (var quest : claimable) {
            quest.setClaimed(true);
            this.getPlayer().addNextPackage(
                    NetMsgId.activity_quest_change_notify,
                    quest.toProto(this.getId(), this.totalScore)
            );
        }

        this.save();

        return change;
    }

    private void notifyUnclaimedQuests() {
        for (var quest : this.getQuests().values()) {
            if (!quest.isClaimed()) {
                this.getPlayer().addNextPackage(
                        NetMsgId.activity_quest_change_notify,
                        quest.toProto(this.getId(), this.totalScore)
                );
            }
        }
    }

    // Events

    @Override
    public void onLogin() {
        var entry = this.getRankEntry();

        if (entry == null || entry.getActivityId() == 0 || entry.getActivityId() == this.getId()) {
            return;
        }

        entry.resetForSeason(this.getId());
        entry.save();

        this.getPassedLevels().clear();
        this.totalScore = 0;
        this.quests = null;
        this.reset();

        this.save();
    }
    
    // Proto

    @Override
    public void encodeActivityMsg(ActivityMsg msg) {
        var proto = msg.getMutableJointDrill();
        var control = this.getControl();
        
        // Meta
        var meta = proto.getMutableMeta()
                .setStartTime(this.inProgress() ? this.runStartTime : 0)
                .setTotalScore(this.totalScore);

        if (this.inProgress()) {
            meta.setLevelId(this.getLevel().getId());
            meta.setFloor(this.getFloor());
            meta.setSimulate(this.isSimulate());

            for (var team : this.getTeams()) {
                meta.addTeams(this.encodeTeam(team));
            }
        }

        // Mode specific state
        if (control != null && control.isMode2()) {
            var mode2 = proto.getMutableMode2();

            if (this.bossHps != null) {
                for (var entry : this.bossHps.int2LongEntrySet()) {
                    mode2.addBossHps(JointDrillBossHp.newInstance().setId(entry.getIntKey()).setHp(entry.getLongValue()));
                }
            }

            if (this.bossHpMaxes != null) {
                for (var entry : this.bossHpMaxes.int2LongEntrySet()) {
                    mode2.addBossHpMaxes(JointDrillBossHp.newInstance().setId(entry.getIntKey()).setHp(entry.getLongValue()));
                }
            }

            if (this.record != null) {
                mode2.setRecord(this.record);
            }
        } else {
            var mode1 = proto.getMutableMode1();

            if (this.bossHpMax > 0) {
                mode1.setBossHp(this.bossHp);
                mode1.setBossHpMax(this.bossHpMax);
            }

            if (this.record != null) {
                mode1.setRecord(this.record);
            }
        }
        
        // Add passed levels
        if (this.isUnlockAll()) {
            for (int levelId : this.getLevelIds()) {
                var info = PublicJointDrill.JointDrillLevel.newInstance()
                        .setLevelId(levelId)
                        .setScore(this.getPassedLevels().getOrDefault(levelId, 0));

                proto.addPassedLevels(info);
            }
        } else {
            for (var entry : this.getPassedLevels().int2IntEntrySet()) {
                var info = PublicJointDrill.JointDrillLevel.newInstance()
                        .setLevelId(entry.getIntKey())
                        .setScore(entry.getIntValue());

                proto.addPassedLevels(info);
            }
        }

        // Add season quests in table order
        var quests = new ArrayList<>(this.getQuests().values());
        quests.sort(Comparator.comparingInt(JointDrillQuest::getOrder));

        for (var quest : quests) {
            proto.addQuests(quest.toProto(this.getId(), this.totalScore));
        }
    }

    private JointDrillTeam encodeTeam(JointDrillBuild team) {
        var proto = JointDrillTeam.newInstance()
                .setBuildId(team.getBuild().getUid())
                .setBuildScore(team.getBuild().getScore())
                .setDamage(team.getDamage())
                .setTime(team.getTime());

        for (int charId : team.getBuild().getCharIds()) {
            var character = this.getPlayer().getCharacters().getCharacterById(charId);

            if (character != null) {
                proto.addChars(
                    JointDrillChar.newInstance()
                        .setCharId(charId)
                        .setCharLevel(character.getLevel())
                );
            }
        }

        return proto;
    }

    private static Int2LongMap readBossHpMap(RepeatedMessage<JointDrillBossHp> proto) {
        var map = new Int2LongLinkedOpenHashMap();

        if (proto != null) {
            for (int i = 0; i < proto.length(); i++) {
                var entry = proto.get(i);
                map.put(entry.getId(), Math.max(entry.getHp(), 0));
            }
        }

        return map;
    }
}
