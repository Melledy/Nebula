package emu.nebula.game.infinitytower;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import emu.nebula.GameConstants;
import emu.nebula.Nebula;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.InfinityTowerLevelDef;
import emu.nebula.data.resources.InfinityTowerSeasonControlDef;
import emu.nebula.data.resources.InfinityTowerSeasonFloorDef;
import emu.nebula.data.resources.InfinityTowerSeasonStageDef;
import emu.nebula.game.achievement.AchievementCondition;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.player.Player;
import emu.nebula.game.player.PlayerChangeInfo;
import emu.nebula.game.player.PlayerManager;
import emu.nebula.game.player.PlayerProgress;

import lombok.Getter;

@Getter
public class InfinityTowerManager extends PlayerManager {
    // Normal levels
    private InfinityTowerLevelDef levelData;
    private int levelId;
    private long buildId;

    // Seasons
    private InfinityTowerSeasonControlDef seasonControl;
    private InfinityTowerSeasonStageDef seasonStage;
    private InfinityTowerSeasonFloorDef seasonFloor;
    private int seasonId;
    private int seasonStageId;
    private int seasonLevelId;
    private long seasonBuildId;
    private int seasonBuildType;

    public InfinityTowerManager(Player player) {
        super(player);
    }

    public PlayerProgress getProgress() {
        return this.getPlayer().getProgress();
    }

    public Map<Integer, InfinityTowerSeasonLog> getSeasonLogs() {
        var logs = this.getProgress().getInfinityTowerSeasonLog();
        
        if (logs == null) {
            // Should never happen
            logs = new HashMap<>();
        }
        
        return logs;
    }

    public int getBountyLevel() {
        return 0;
    }
    
    // Regular levels

    public boolean apply(int levelId, long buildId) {
        // Verify level data
        var data = GameData.getInfinityTowerLevelDataTable().get(levelId);
        if (data == null) {
            return false;
        }

        // Set level id
        this.levelData = data;
        this.levelId = levelId;

        // Set build id
        if (buildId >= 0) {
            this.buildId = buildId;
        }

        // Success
        return true;
    }

    public PlayerChangeInfo settle(int value) {
        // Verify level data
        if (this.getLevelData() == null) {
            return null;
        }

        // Init change info
        var change = new PlayerChangeInfo();

        // Check if the player has won or not TODO
        if (value != 1) {
            // Player lost, so we return nothing
            return change;
        }

        // Check logs if the player has completed the level already
        int highestLevel = this.getProgress().getInfinityTowerLog().get(this.getLevelData().getTowerId());
        if (highestLevel >= this.getLevelId()) {
            return change;
        }

        // Calculate rewards
        var rewards = this.getLevelData().generateRewards();

        // Add items to player
        this.getPlayer().getInventory().addItems(rewards, change);

        // Set rewards in change info
        change.setExtraData(rewards);

        // Log in player progress
        this.getPlayer().getProgress().addInfinityTowerLog(this.getLevelData());

        // Trigger achievement
        this.getPlayer().trigger(AchievementCondition.InfinityTowerClearSpecificFloor, 10, this.getLevelId(), 0);

        // Clear instance
        this.levelId = 0;
        this.buildId = 0;

        // Success
        return change.setSuccess(true);
    }

    // Seasonal levels
    
    /**
     * Season tower access requires clearing a specific normal tower level.
     * Mirrors the client's CheckTowerUnLock comparison of difficulty and floor.
     */
    private boolean isSeasonUnlocked() {
        var required = GameData.getInfinityTowerLevelDataTable().get(GameConstants.INFINITY_TOWER_SEASON_PREV_LEVEL_ID);
        if (required == null || required.getTowerId() <= 0) {
            return true;
        }

        int lastLevelId = this.getProgress().getInfinityTowerLog().get(required.getTowerId());
        if (lastLevelId == 0) {
            return false;
        }

        var last = GameData.getInfinityTowerLevelDataTable().get(lastLevelId);
        if (last == null) {
            return false;
        }

        int requiredDiff = required.getDifficultyId();
        int lastDiff = last.getDifficultyId();
        if (requiredDiff < lastDiff) {
            return true;
        }
        if (requiredDiff == lastDiff) {
            return required.getFloor() <= last.getFloor();
        }
        return false;
    }

    /**
     * Start a season level run. The stage must belong to the season and the level
     * must be one of the stage's floors. Stages are unlocked by clearing all the
     * floors of the previous stage.
     */
    public boolean applySeason(int seasonId, int stageId, int levelId, long buildId, int buildType) {
        var control = GameData.getInfinityTowerSeasonControlDataTable().get(seasonId);
        if (control == null || !this.isSeasonUnlocked()) {
            return false;
        }

        var stage = GameData.getInfinityTowerSeasonStageDataTable().get(stageId);
        if (stage == null || stage.getGroupId() != control.getStageGroupId()) {
            return false;
        }

        var floor = GameData.getInfinityTowerSeasonFloorDataTable().get(levelId);
        if (floor == null || floor.getGroupId() != stageId) {
            return false;
        }

        var seasonLog = this.getSeasonLogs().get(seasonId);
        if (!this.isStageUnlocked(seasonLog, stage)) {
            return false;
        }

        this.seasonControl = control;
        this.seasonStage = stage;
        this.seasonFloor = floor;
        this.seasonId = seasonId;
        this.seasonStageId = stageId;
        this.seasonLevelId = levelId;
        this.seasonBuildId = buildId;
        this.seasonBuildType = buildType == GameConstants.INFINITY_TOWER_SEASON_BUILD_TYPE_TRIAL ? GameConstants.INFINITY_TOWER_SEASON_BUILD_TYPE_TRIAL : 1;
        
        // Success
        return true;
    }

    /**
     * Save the score of a season level run. Only the best score per floor is kept.
     */
    public PlayerChangeInfo settleSeason(int seasonId, int score, int costSeconds) {
        if (this.getSeasonFloor() == null || this.getSeasonStage() == null || this.seasonId == 0 || seasonId != this.seasonId) {
            return null;
        }

        var change = new PlayerChangeInfo();
        change.setExtraData(new ItemParamMap());

        // The client only settles a successful run, which requires the first star threshold
        int minScore = this.seasonFloor.getStarScore(1);
        if (minScore > 0 && score < minScore) {
            return change;
        }

        // Get/create season log
        var seasonLog = this.getSeasonLogs().computeIfAbsent(this.seasonId, InfinityTowerSeasonLog::new);
        var stageLog = seasonLog.getOrCreateStage(this.seasonStageId);
        var record = stageLog.getLevels().get(this.seasonLevelId);

        if (record == null) {
            record = new InfinityTowerSeasonLevelLog(this.seasonLevelId);
            stageLog.getLevels().put(this.seasonLevelId, record);
        }

        // Update log
        if (score > record.getScore()) {
            record.setBuildId(this.seasonBuildId);
            record.setBuildType(this.seasonBuildType);
            record.setScore(score);
            record.setCostSeconds(costSeconds);
        } else if (score == record.getScore() && costSeconds < record.getCostSeconds()) {
            record.setCostSeconds(costSeconds);
        }

        // Save to database
        this.saveSeasonLog(seasonLog);
        
        // Clears current seasonal run
        this.clearSeasonRun();

        // Success
        return change.setSuccess(true);
    }

    /**
     * Claim every available star reward of a season.
     */
    public PlayerChangeInfo claimSeasonStarRewards(int seasonId) {
        var control = GameData.getInfinityTowerSeasonControlDataTable().get(seasonId);
        if (control == null) {
            return null;
        }
        
        var seasonLog = this.getSeasonLogs().get(seasonId);
        if (seasonLog == null) {
            return null;
        }
        
        int stars = this.getSeasonStars(seasonLog);
        var rewards = new ItemParamMap();
        boolean claimed = false;

        for (var data : GameData.getInfinityTowerSeasonControlStarRewardDataTable().values()) {
            if (data.getControlId() != seasonId || data.getStarNeed() <= 0 || data.getStarNeed() > stars) {
                continue;
            }

            int bit = 1 << (data.getIndex() - 1);
            if ((seasonLog.getStarRewards() & bit) != 0) {
                continue;
            }

            seasonLog.setStarRewards(seasonLog.getStarRewards() | bit);
            if (data.getReward1Tid() > 0 && data.getReward1Qty() > 0) {
                rewards.add(data.getReward1Tid(), data.getReward1Qty());
            }
            claimed = true;
        }

        return this.finishClaim(seasonLog, rewards, claimed);
    }

    /**
     * Claim every available star reward of a season stage.
     */
    public PlayerChangeInfo claimStageStarRewards(int seasonId, int stageId) {
        // Stage rewards remain claimable after the season ends (as in the client)
        var control = GameData.getInfinityTowerSeasonControlDataTable().get(seasonId);
        if (control == null) {
            return null;
        }
        
        var stage = GameData.getInfinityTowerSeasonStageDataTable().get(stageId);
        if (stage == null || stage.getGroupId() != control.getStageGroupId()) {
            return null;
        }

        var seasonLog = this.getSeasonLogs().get(seasonId);
        if (seasonLog == null) {
            return null;
        }

        var stageLog = seasonLog.getStages().get(stageId);
        if (stageLog == null) {
            return null;
        }

        int score = this.getStageScore(seasonLog, stage);
        var rewards = new ItemParamMap();
        boolean claimed = false;

        for (var data : GameData.getInfinityTowerSeasonStageStarRewardDataTable().values()) {
            if (data.getStageId() != stageId) {
                continue;
            }

            int threshold = stage.getStarScore(data.getIndex());
            if (threshold <= 0 || score < threshold) {
                continue;
            }

            int bit = 1 << (data.getIndex() - 1);
            if ((stageLog.getStarRewards() & bit) != 0) {
                continue;
            }

            stageLog.setStarRewards(stageLog.getStarRewards() | bit);
            
            if (data.getReward1Tid() > 0 && data.getReward1Qty() > 0) {
                rewards.add(data.getReward1Tid(), data.getReward1Qty());
            }
            
            claimed = true;
        }

        return this.finishClaim(seasonLog, rewards, claimed);
    }

    private PlayerChangeInfo finishClaim(InfinityTowerSeasonLog seasonLog, ItemParamMap rewards, boolean claimed) {
        // Skip the rest of the function if failure
        if (!claimed) {
            return null;
        }

        // Save to database
        this.saveSeasonLog(seasonLog);

        // Create change info
        var change = this.getPlayer().getInventory().addItems(rewards);
        change.setExtraData(rewards);
        
        // Success
        return change.setSuccess(true);
    }

    private boolean isStageUnlocked(InfinityTowerSeasonLog seasonLog, InfinityTowerSeasonStageDef stage) {
        if (stage.getPrevStageId() == 0) {
            return true;
        }

        var prevStage = GameData.getInfinityTowerSeasonStageDataTable().get(stage.getPrevStageId());
        if (prevStage == null) {
            return false;
        }

        var floors = this.getStageFloors(prevStage.getId());
        if (floors.isEmpty()) {
            return false;
        }

        var stageLog = seasonLog == null ? null : seasonLog.getStages().get(prevStage.getId());
        if (stageLog == null) {
            return false;
        }

        for (var floor : floors) {
            if (!stageLog.getLevels().containsKey(floor.getId())) {
                return false;
            }
        }

        return true;
    }

    private List<InfinityTowerSeasonFloorDef> getStageFloors(int stageId) {
        return GameData.getInfinityTowerSeasonFloorDataTable().values().stream()
                .filter(floor -> floor.getGroupId() == stageId)
                .sorted(Comparator.comparingInt(InfinityTowerSeasonFloorDef::getFloorOrder))
                .toList();
    }

    private int getStageScore(InfinityTowerSeasonLog seasonLog, InfinityTowerSeasonStageDef stage) {
        var stageLog = seasonLog.getStages().get(stage.getId());
        if (stageLog == null) {
            return 0;
        }

        int score = 0;
        for (var floor : this.getStageFloors(stage.getId())) {
            var record = stageLog.getLevels().get(floor.getId());
            if (record != null) {
                score += record.getScore();
            }
        }
        
        return score;
    }

    private int getSeasonStars(InfinityTowerSeasonLog seasonLog) {
        int stars = 0;
        
        for (var stage : GameData.getInfinityTowerSeasonStageDataTable().values()) {
            if (stage.getGroupId() == seasonLog.getSeasonId()) {
                stars += this.getStageStars(seasonLog, stage);
            }
        }
        
        return stars;
    }

    private int getStageStars(InfinityTowerSeasonLog seasonLog, InfinityTowerSeasonStageDef stage) {
        var stageLog = seasonLog.getStages().get(stage.getId());
        if (stageLog == null) {
            return 0;
        }

        var floors = this.getStageFloors(stage.getId());
        if (floors.isEmpty()) {
            return 0;
        }

        if (stage.getStageType() != GameConstants.INFINITY_TOWER_SEASON_STAGE_TYPE_HARD) {
            var floor = floors.get(0);
            return this.getFloorStars(floor, stageLog.getLevels().get(floor.getId()));
        }

        int score = this.getStageScore(seasonLog, stage);
        int stars = 0;
        for (int star = 1; star <= 4; star++) {
            int threshold = stage.getStarScore(star);
            if (threshold > 0 && score >= threshold) {
                stars++;
            }
        }
        
        return stars;
    }

    private int getFloorStars(InfinityTowerSeasonFloorDef floor, InfinityTowerSeasonLevelLog record) {
        if (record == null) {
            return 0;
        }

        int stars = 0;
        for (int star = 1; star <= 4; star++) {
            int threshold = floor.getStarScore(star);
            if (threshold > 0 && record.getScore() >= threshold) {
                stars++;
            }
        }
        
        return stars;
    }

    private void clearSeasonRun() {
        this.seasonControl = null;
        this.seasonStage = null;
        this.seasonFloor = null;
        this.seasonId = 0;
        this.seasonStageId = 0;
        this.seasonLevelId = 0;
        this.seasonBuildId = 0;
        this.seasonBuildType = 0;
    }
    
    // Database

    private void saveSeasonLog(InfinityTowerSeasonLog seasonLog) {
        Nebula.getGameDatabase().update(this.getProgress(), this.getPlayerUid(), "infinityTowerSeasonLog." + seasonLog.getSeasonId(), seasonLog, true);
    }
}
