package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "InfinityTowerSeasonFloor.json")
public class InfinityTowerSeasonFloorDef extends BaseDef {
    private int Id;
    private int GroupId;
    private int FloorOrder;
    private int StageType;
    private int FloorId;
    private int NormalScore;
    private int EliteScore;
    private int ScorePhaseGroupId;
    private int ScoreGetSwitchGroup;
    private int StarScore1;
    private int StarScore2;
    private int StarScore3;
    private int StarScore4;

    @Override
    public int getId() {
        return Id;
    }

    public int getStarScore(int star) {
        return switch (star) {
            case 1 -> StarScore1;
            case 2 -> StarScore2;
            case 3 -> StarScore3;
            case 4 -> StarScore4;
            default -> 0;
        };
    }
}
