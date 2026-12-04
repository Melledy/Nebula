package emu.nebula.game.infinitytower;

import java.util.HashMap;
import java.util.Map;

import dev.morphia.annotations.Entity;

import emu.nebula.proto.Public.InfinityTowerSeason;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity(useDiscriminator = false)
public class InfinityTowerSeasonLog {
    private int seasonId;
    private int starRewards;
    private Map<Integer, InfinityTowerSeasonStageLog> stages;

    @Deprecated // Morphia only
    public InfinityTowerSeasonLog() {
        
    }

    public InfinityTowerSeasonLog(int seasonId) {
        this.seasonId = seasonId;
        this.stages = new HashMap<>();
    }

    public InfinityTowerSeasonStageLog getOrCreateStage(int stageId) {
        return this.stages.computeIfAbsent(stageId, InfinityTowerSeasonStageLog::new);
    }
    
    // Proto
    
    public InfinityTowerSeason toProto() {
        var proto = InfinityTowerSeason.newInstance()
            .setSeasonId(this.getSeasonId())
            .setStarRewards(this.getStarRewards());
        
        for (var stageLog : this.getStages().values()) {
            proto.addStages(stageLog.toProto());
        }
        
        return proto;
    }
}
