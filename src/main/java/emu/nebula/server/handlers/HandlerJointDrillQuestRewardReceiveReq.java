package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.net.HandlerId;
import emu.nebula.game.activity.type.JointDrillActivity;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.joint_drill_quest_reward_receive_req)
public class HandlerJointDrillQuestRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Get joint drill activity
        var activity = session.getPlayer().getActivityManager().getFirstActivity(JointDrillActivity.class);

        if (activity == null) {
            return session.encodeMsg(NetMsgId.joint_drill_quest_reward_receive_failed_ack);
        }

        // Claim all completed season quests (request body is proto.Nil)
        var change = activity.claimQuests();

        if (change == null) {
            return session.encodeMsg(NetMsgId.joint_drill_quest_reward_receive_failed_ack);
        }

        // Encode and send
        return session.encodeMsg(NetMsgId.joint_drill_quest_reward_receive_succeed_ack, change.toProto());
    }

}
