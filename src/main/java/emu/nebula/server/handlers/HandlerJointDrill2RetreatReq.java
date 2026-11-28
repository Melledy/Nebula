package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.net.HandlerId;
import emu.nebula.game.activity.type.JointDrillActivity;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.joint_drill_2_retreat_req)
public class HandlerJointDrill2RetreatReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var activity = session.getPlayer().getActivityManager().getFirstActivity(JointDrillActivity.class);

        if (activity == null || !activity.retreat()) {
            return session.encodeMsg(NetMsgId.joint_drill_2_retreat_failed_ack);
        }

        return session.encodeMsg(NetMsgId.joint_drill_2_retreat_succeed_ack);
    }

}
