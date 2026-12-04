package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import emu.nebula.util.Utils;
import lombok.Getter;

@Getter
@ResourceType(name = "InfinityTowerSeasonControl.json")
public class InfinityTowerSeasonControlDef extends BaseDef {
    private int Id;
    private String Name;
    private String OpenTime;
    private String EndTime;
    private int StageGroupId;

    private transient long openTimeSec;
    private transient long endTimeSec;

    @Override
    public int getId() {
        return Id;
    }

    @Override
    public void onLoad() {
        this.openTimeSec = Utils.dateToSeconds(this.OpenTime);
        this.endTimeSec = Utils.dateToSeconds(this.EndTime);
    }

    public boolean isOpen(long nowSec) {
        return this.openTimeSec > 0 && nowSec >= this.openTimeSec;
    }

    public boolean isEnded(long nowSec) {
        return this.endTimeSec > 0 && nowSec >= this.endTimeSec;
    }

    public boolean isActive(long nowSec) {
        return this.isOpen(nowSec) && !this.isEnded(nowSec);
    }
}
