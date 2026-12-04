package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemParamMap;
import lombok.Getter;

@Getter
@ResourceType(name = "InfinityTowerSeasonControlStarReward.json")
public class InfinityTowerSeasonControlStarRewardDef extends BaseDef {
    private int Id;
    private int Index;
    private int ControlId;
    private int StarNeed;
    private int Reward1Tid;
    private int Reward1Qty;

    private transient ItemParamMap rewards;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        this.rewards = new ItemParamMap();
        if (this.Reward1Tid > 0 && this.Reward1Qty > 0) {
            this.rewards.add(this.Reward1Tid, this.Reward1Qty);
        }
    }
}
