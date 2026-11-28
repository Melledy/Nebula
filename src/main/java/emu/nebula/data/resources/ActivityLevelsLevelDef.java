package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.data.RewardPreviewParser;
import emu.nebula.game.instance.InstanceData;
import emu.nebula.game.inventory.ItemRewardList;

import lombok.Getter;

@Getter
@ResourceType(name = "ActivityLevelsLevel.json")
public class ActivityLevelsLevelDef extends BaseDef implements InstanceData {
    private int Id;
    private int ActivityId;
    private int EnergyConsume;
    private String CompleteRewardPreview;
    
    private transient ItemRewardList firstRewards;
    private transient ItemRewardList rewards;
    
    @Override
    public int getId() {
        return Id;
    }

    @Override
    public int getNeedWorldClass() {
        return 0;
    }
    
    @Override
    public void onLoad() {
        // Init reward lists
        this.firstRewards = new ItemRewardList();
        this.rewards = new ItemRewardList();
        
        // Parse rewards
        RewardPreviewParser.parse(this.CompleteRewardPreview, this.firstRewards, this.rewards);
    }
}
