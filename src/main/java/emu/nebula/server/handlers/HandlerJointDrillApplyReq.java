package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.JointDrillApply.JointDrillApplyReq;
import emu.nebula.proto.JointDrillApply.JointDrillApplyResp;
import emu.nebula.net.HandlerId;
import emu.nebula.game.activity.type.JointDrillActivity;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.joint_drill_apply_req)
public class HandlerJointDrillApplyReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Get joint drill activity
        var activity = session.getPlayer().getActivityManager().getFirstActivity(JointDrillActivity.class);

        if (activity == null) {
            return session.encodeMsg(NetMsgId.joint_drill_apply_failed_ack);
        }

        // Parse request
        var req = JointDrillApplyReq.parseFrom(message);

        // Apply for joint drill stage
        var change = activity.apply(req.getLevelId(), req.getBuildId(), req.getSimulate(), req.getBossHp(), req.getBossHpMax());

        if (change == null) {
            return session.encodeMsg(NetMsgId.joint_drill_apply_failed_ack);
        }

        // Create response packet
        var rsp = JointDrillApplyResp.newInstance()
                .setStarTime(activity.getRunStartTime())
                .setChange(change.toProto());

        // Encode and send
        return session.encodeMsg(NetMsgId.joint_drill_apply_succeed_ack, rsp);
    }

}
