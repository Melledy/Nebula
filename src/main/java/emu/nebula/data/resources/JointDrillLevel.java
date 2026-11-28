package emu.nebula.data.resources;

import emu.nebula.game.inventory.ItemRewardList;

public interface JointDrillLevel {
    int getId();

    int getDrillLevelGroupId();

    int getPreLevelId();

    int getMaxBattleNum();

    int getBattleTime();

    int getTimeScore();

    int getScorePerSec();

    int getLevelScore();

    int getBaseHpScore();

    ItemRewardList getFirstRewards();

    ItemRewardList getRewards();
}
