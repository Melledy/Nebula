package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "JointDrillControl.json")
public class JointDrillControlDef extends BaseDef {
    private int Id;
    private int Type;

    private int DrillStartTime;
    private int DrillDurationTime;

    private int DrillLevelGroupId;
    private int DrillQuestGroupId;

    @Override
    public int getId() {
        return Id;
    }

    public boolean isMode2() {
        return this.Type == 2;
    }
}
