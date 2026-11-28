package emu.nebula.game.jointdrill;

import dev.morphia.annotations.Entity;

import emu.nebula.data.resources.JointDrillQuestDef;
import emu.nebula.proto.Public.ActivityQuest;
import emu.nebula.proto.Public.QuestProgress;

import lombok.Getter;
import lombok.Setter;

/**
 * Per-player claim state for a Joint Drill score quest. Progress is driven by the activity's
 * cumulative totalScore.
 */
@Getter
@Entity(useDiscriminator = false)
public class JointDrillQuest {
    private int id;
    private int goal;
    private int order;

    @Setter
    private boolean claimed;

    @Deprecated // Morphia only
    public JointDrillQuest() {

    }

    public JointDrillQuest(JointDrillQuestDef data) {
        this.id = data.getId();
        this.goal = data.getGoal();
        this.order = data.getOrder();
    }

    public boolean isComplete(int progress) {
        return progress >= this.getGoal();
    }

    private int getStatus(int progress) {
        if (this.isClaimed()) {
            return 2;
        } else if (this.isComplete(progress)) {
            return 1;
        }

        return 0;
    }

    // Proto

    public ActivityQuest toProto(int activityId, int progress) {
        var info = ActivityQuest.newInstance()
                .setActivityId(activityId)
                .setId(this.getId())
                .setStatus(this.getStatus(progress));

        info.addProgress(
            QuestProgress.newInstance()
                .setCur(Math.min(progress, this.getGoal()))
                .setMax(this.getGoal())
        );

        return info;
    }
}
