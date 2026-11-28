package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.util.JsonUtils;
import lombok.Getter;

@Getter
@ResourceType(name = "JointDrillQuest.json")
public class JointDrillQuestDef extends BaseDef {
    private int Id;
    private int GroupId;
    private int Order;

    private String CompleteCondParams;

    private int AwardItemTid1;
    private int AwardItemNum1;
    private int AwardItemTid2;
    private int AwardItemNum2;

    private transient int[] params;
    private transient ItemParamMap rewards;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        var decoded = JsonUtils.decode(this.CompleteCondParams, int[].class);
        this.params = decoded != null ? decoded : new int[0];

        this.rewards = new ItemParamMap();

        if (this.AwardItemTid1 > 0 && this.AwardItemNum1 > 0) {
            this.rewards.add(this.AwardItemTid1, this.AwardItemNum1);
        }
        if (this.AwardItemTid2 > 0 && this.AwardItemNum2 > 0) {
            this.rewards.add(this.AwardItemTid2, this.AwardItemNum2);
        }
    }

    public int getGoal() {
        return this.params.length > 0 ? this.params[0] : 0;
    }
}
