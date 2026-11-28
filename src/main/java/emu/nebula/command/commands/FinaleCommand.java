package emu.nebula.command.commands;

import emu.nebula.GameConstants;
import emu.nebula.command.Command;
import emu.nebula.command.CommandArgs;
import emu.nebula.command.CommandHandler;
import emu.nebula.game.activity.type.JointDrillActivity;
import emu.nebula.game.player.Player;
import emu.nebula.net.NetMsgId;
import emu.nebula.util.Utils;

@Command(
        label = "finale",
        permission = "player.jointdrill",
        requireTarget = false,
        desc = "!finale | lists the A Finale Echoing helpers. !finale unlockall [@uid]. !finale tickets [amount] [@uid]."
)
public class FinaleCommand implements CommandHandler {
    private static final int DEFAULT_TICKETS = 999;
    private static final int TICKET_TOPUP_BELOW = 50;
    private static final String RELOG_HINT = " Restart the game to see the change.";

    @Override
    public String execute(CommandArgs args) {
        var target = args.getTarget();

        if (args.size() == 0) {
            return """
                    A Finale Echoing helpers:
                      !finale unlockall [@uid]         clears every level of the running season and
                                                       tops up finale echoing tickets
                      !finale tickets [amount] [@uid]  gives finale echoing tickets
                    """.stripTrailing();
        }

        String sub = args.get(0);

        if (!sub.equalsIgnoreCase("unlockall") && !sub.equalsIgnoreCase("tickets")) {
            return "Unknown subcommand '" + sub + "'. Use !finale for the list.";
        }

        if (target == null && args.getTargetUid() != 0) {
            return "Player @" + args.getTargetUid() + " not found or offline.";
        }

        if (target == null) {
            return "No @id specified. Run in-game or add @UID to target someone from console.";
        }

        return sub.equalsIgnoreCase("unlockall") ? this.unlockAll(target) : this.addTickets(target, args);
    }

    private String unlockAll(Player target) {
        var activity = target.getActivityManager().getFirstActivity(JointDrillActivity.class);

        if (activity == null) {
            return "No A Finale Echoing season is registered. Check serverOptions.finaleEchoingSeasonId and the JointDrillControl table.";
        }

        var levels = activity.getLevelIds();

        if (levels.isEmpty()) {
            return "Season " + activity.getId() + " has no levels in the loaded tables.";
        }

        int newly = 0;

        for (int levelId : levels) {
            if (!activity.getPassedLevels().containsKey(levelId)) {
                activity.getPassedLevels().put(levelId, 0);
                newly++;
            }
        }

        activity.save();

        int held = target.getInventory().getResourceCount(GameConstants.JOINT_DRILL_TICKET_ID);
        int added = 0;

        if (held < TICKET_TOPUP_BELOW) {
            var change = target.getInventory().addItem(GameConstants.JOINT_DRILL_TICKET_ID, DEFAULT_TICKETS);
            target.addNextPackage(NetMsgId.items_change_notify, change.toProto());
            added = DEFAULT_TICKETS;
            held = target.getInventory().getResourceCount(GameConstants.JOINT_DRILL_TICKET_ID);
        }

        var message = new StringBuilder();
        message.append("Unlocked all ").append(levels.size()).append(" levels of season ").append(activity.getId())
                .append(" for ").append(target.getName()).append(" (").append(newly).append(" newly cleared),");

        if (added > 0) {
            message.append(" and added ").append(added).append(" finale echoing tickets. Now holding ").append(held).append(".");
        } else {
            message.append(" finale echoing tickets left untouched, already holding ").append(held).append(".");
        }

        message.append(RELOG_HINT);

        return message.toString();
    }

    private String addTickets(Player target, CommandArgs args) {
        int amount = DEFAULT_TICKETS;

        if (args.size() > 1) {
            amount = Utils.parseSafeInt(args.get(1));

            if (amount <= 0) {
                return "'" + args.get(1) + "' is not a valid amount. Use !finale for the list.";
            }
        }

        var change = target.getInventory().addItem(GameConstants.JOINT_DRILL_TICKET_ID, amount);
        target.addNextPackage(NetMsgId.items_change_notify, change.toProto());

        int held = target.getInventory().getResourceCount(GameConstants.JOINT_DRILL_TICKET_ID);

        return "Added " + amount + " finale echoing tickets to " + target.getName()
                + ". Now holding " + held + ".";
    }
}
