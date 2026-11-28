package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.JointDrillGiveUp.JointDrillGiveUpReq;
import emu.nebula.net.HandlerId;
import emu.nebula.game.activity.type.JointDrillActivity;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.joint_drill_give_up_req)
public class HandlerJointDrillGiveUpReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Get joint drill activity
        var activity = session.getPlayer().getActivityManager().getFirstActivity(JointDrillActivity.class);

        if (activity == null) {
            return session.encodeMsg(NetMsgId.joint_drill_give_up_failed_ack);
        }

        // Parse request
        var req = JointDrillGiveUpReq.parseFrom(message);

        // Remember where the run stopped
        activity.syncState(req.getFloor(), req.getBossHp(), 0L, req.getTime(), req.getDamage(), req.getRecord().toArray());

        // Give up
        var score = activity.giveup(req.getTime(), req.getDamage());

        if (score == null) {
            return session.encodeMsg(NetMsgId.joint_drill_give_up_failed_ack);
        }

        // Encode and send
        return session.encodeMsg(NetMsgId.joint_drill_give_up_succeed_ack, score.toProto());
    }

}
