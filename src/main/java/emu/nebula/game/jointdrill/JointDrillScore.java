package emu.nebula.game.jointdrill;

import emu.nebula.data.resources.JointDrillLevel;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.player.PlayerChangeInfo;
import emu.nebula.proto.PublicJointDrill.JointDrillSettle;
import lombok.Getter;
import lombok.Setter;

@Getter
public class JointDrillScore {
    // Scores
    private int fight;
    private int hp;
    private int difficulty;
    private int total;

    // Leaderboard rank before and after this run (0 when unchanged)
    @Setter private int oldRank;
    @Setter private int newRank;
    
    // Items
    private PlayerChangeInfo change;
    private ItemParamMap rewards;
    
    public JointDrillScore() {
        this.change = new PlayerChangeInfo();
        this.rewards = new ItemParamMap();
    }
    
    public void calculateScore(JointDrillLevel level, int time) {
        // Clamp time
        time = Math.max(time, 0);
        
        // Get time penalty
        int timePenalty = (int) (level.getScorePerSec() * (time / 1000D));
        
        // Calculate scores
        this.difficulty = level.getLevelScore();
        this.hp = level.getBaseHpScore();
        this.fight = Math.max(level.getTimeScore() - timePenalty, 0);
        
        // Calculate total score
        this.total = this.difficulty + this.hp + this.fight;
    }

    public void calculatePartialScore(JointDrillLevel level, long dealtHp, long totalHp) {
        // Damage ratio, clamped to 0..1
        double ratio = 0D;

        if (totalHp > 0 && dealtHp > 0) {
            ratio = Math.min(1D, (double) dealtHp / (double) totalHp);
        }

        // Full time penalty, the timer is considered spent
        int timePenalty = level.getScorePerSec() * Math.max(level.getBattleTime(), 0);

        // Calculate scores
        this.difficulty = (int) (level.getLevelScore() * ratio);
        this.hp = (int) (level.getBaseHpScore() * ratio);
        this.fight = (int) Math.max(level.getTimeScore() * ratio - timePenalty, 0);

        // Calculate total score
        this.total = this.difficulty + this.hp + this.fight;
    }

    // Proto

    public JointDrillSettle toProto() {
        return JointDrillSettle.newInstance()
                .setFightScore(this.fight)
                .setDifficultyScore(this.difficulty)
                .setHpScore(this.hp)
                .setOld(this.oldRank)
                .setNew(this.newRank)
                .setChange(this.change.toProto());
    }
}
