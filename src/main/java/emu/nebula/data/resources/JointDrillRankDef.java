package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemParamMap;
import lombok.Getter;

/**
 * Joint Drill rank reward bracket. RankLower is the upper percentile cutoff in basis points
 * (e.g. 1000 = top 10%, 10000 = top 100%).
 */
@Getter
@ResourceType(name = "JointDrillRank.json")
public class JointDrillRankDef extends BaseDef {
    private int Id;
    private int RankLower;

    private int AwardItemTid1;
    private int AwardItemNum1;
    private int AwardItemTid2;
    private int AwardItemNum2;
    private int AwardItemTid3;
    private int AwardItemNum3;

    private transient ItemParamMap rewards;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        this.rewards = new ItemParamMap();

        if (this.AwardItemTid1 > 0 && this.AwardItemNum1 > 0) {
            this.rewards.add(this.AwardItemTid1, this.AwardItemNum1);
        }
        if (this.AwardItemTid2 > 0 && this.AwardItemNum2 > 0) {
            this.rewards.add(this.AwardItemTid2, this.AwardItemNum2);
        }
        if (this.AwardItemTid3 > 0 && this.AwardItemNum3 > 0) {
            this.rewards.add(this.AwardItemTid3, this.AwardItemNum3);
        }
    }
}
