package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "ActivityStoryChapter.json")
public class ActivityStoryChapterDef extends BaseDef {
    private int Id;
    private int ChapterId;

    @Override
    public int getId() {
        return this.Id;
    }
}
