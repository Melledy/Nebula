package emu.nebula.data.resources;

import emu.nebula.data.BaseDef;
import emu.nebula.data.ResourceType;
import lombok.Getter;

@Getter
@ResourceType(name = "CharRaritySequence.json")
public class CharRaritySequenceDef extends BaseDef {
    private int Id;
    private int Grade;
    private int AdvanceLvl;
    private int LvLimit;
    private int WorldClassLimit;
    
    @Override
    public int getId() {
        return Id;
    }
}