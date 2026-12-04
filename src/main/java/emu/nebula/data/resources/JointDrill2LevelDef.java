package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemRewardList;
import emu.nebula.game.jointdrill.JointDrillLevelData;

import lombok.Getter;

@Getter
@ResourceType(name = "JointDrill_2_Level.json")
public class JointDrill2LevelDef extends BaseDef implements JointDrillLevelData {
    private int Id;
    private int DrillLevelGroupId;
    private int PreLevelId;

    private int MaxBattleNum;
    private int BattleTime;
    
    private int TimeScore;
    private int ScorePerSec;
    private int LevelScore;
    private int BaseHpScore;
    
    private String RewardPreview;
    
    private transient ItemRewardList firstRewards;
    private transient ItemRewardList rewards;
    
    @Override
    public int getId() {
        return Id;
    }
    
    @Override
    public void onLoad() {
        this.firstRewards = new ItemRewardList();
        this.rewards = new ItemRewardList();
        
        this.parseRewards(this.RewardPreview, this.firstRewards, this.rewards);
    }
}
