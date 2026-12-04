package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "InfinityTowerSeasonStage.json")
public class InfinityTowerSeasonStageDef extends BaseDef {
    private int Id;
    private int GroupId;
    private int StageOrder;
    private int StageType;
    private int SeasonFloorId;
    private String Name;
    private int PrevStageId;
    private int MaxStar;
    private int RecommendLv;
    private int RecommendBuildRank;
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
