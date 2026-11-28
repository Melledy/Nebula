package emu.nebula.data;

import emu.nebula.game.inventory.ItemRewardList;
import emu.nebula.game.inventory.ItemRewardParam;
import emu.nebula.util.JsonUtils;

/**
 * Parser for the RewardPreview/CompleteRewardPreview table columns, which carry the rows
 * [itemId, amount, isFirstClear] (optionally [itemId, min, max, isFirstClear]).
 */
public final class RewardPreviewParser {
    private RewardPreviewParser() {
    }

    /**
     * Splits a preview column into the first clear list and the repeat list. Both lists are left
     * untouched when the column is empty.
     */
    public static void parse(String preview, ItemRewardList firstRewards, ItemRewardList rewards) {
        var awards = JsonUtils.decodeList(preview, int[].class);

        if (awards == null) {
            return;
        }

        for (int[] award : awards) {
            if (award.length < 2) {
                continue;
            }

            int itemId = award[0];
            int min = award[1];
            int max = award.length >= 4 ? award[2] : min;
            boolean isFirst = award.length >= 3 && award[award.length - 1] == 1;

            if (min == -1) {
                min = 0;
                max = 1;
            }

            var reward = new ItemRewardParam(itemId, min, max);

            if (isFirst) {
                firstRewards.add(reward);
            } else {
                rewards.add(reward);
            }
        }
    }
}
