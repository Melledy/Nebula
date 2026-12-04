package emu.nebula.game.infinitytower;

import dev.morphia.annotations.Entity;

import emu.nebula.proto.Public.InfinityTowerSeasonLevel;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity(useDiscriminator = false)
public class InfinityTowerSeasonLevelLog {
    private int id;
    private long buildId;
    private int buildType;
    private int score;
    private int costSeconds;

    @Deprecated // Morphia only
    public InfinityTowerSeasonLevelLog() {
        
    }

    public InfinityTowerSeasonLevelLog(int id) {
        this.id = id;
    }
    
    // Proto

    public InfinityTowerSeasonLevel toProto() {
        var proto = InfinityTowerSeasonLevel.newInstance()
            .setId(this.getId())
            .setBuildId(this.getBuildId())
            .setBuildTypeValue(this.getBuildType())
            .setScore(this.getScore())
            .setCostSeconds(this.getCostSeconds());
        
        return proto;
    }
}
