package emu.nebula.game.infinitytower;

import java.util.HashMap;
import java.util.Map;

import dev.morphia.annotations.Entity;

import emu.nebula.proto.Public.InfinityTowerSeasonLevel;
import emu.nebula.proto.Public.InfinityTowerSeasonStage;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity(useDiscriminator = false)
public class InfinityTowerSeasonStageLog {
    private int stageId;
    private int starRewards;
    private Map<Integer, InfinityTowerSeasonLevelLog> levels;

    @Deprecated // Morphia only
    public InfinityTowerSeasonStageLog() {
        
    }

    public InfinityTowerSeasonStageLog(int stageId) {
        this.stageId = stageId;
        this.levels = new HashMap<>();
    }

    public InfinityTowerSeasonLevelLog getOrCreateLevel(int levelId) {
        return this.levels.computeIfAbsent(levelId, InfinityTowerSeasonLevelLog::new);
    }

    // Proto

    public InfinityTowerSeasonStage toProto() {
        var proto = InfinityTowerSeasonStage.newInstance()
            .setStageId(this.getStageId())
            .setStarRewards(this.getStarRewards());

            for (var levelLog : this.getLevels().values()) {
                proto.addLevels(InfinityTowerSeasonLevel.newInstance()
                    .setId(levelLog.getId())
                    .setBuildId(levelLog.getBuildId())
                    .setBuildTypeValue(levelLog.getBuildType())
                    .setScore(levelLog.getScore())
                    .setCostSeconds(levelLog.getCostSeconds()));
            }
        
        return proto;
    }
}
