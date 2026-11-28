package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.JointDrill2Sync.JointDrill2SyncReq;
import emu.nebula.net.HandlerId;
import emu.nebula.game.activity.type.JointDrillActivity;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.joint_drill_2_sync_req)
public class HandlerJointDrill2SyncReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Get joint drill activity
        var activity = session.getPlayer().getActivityManager().getFirstActivity(JointDrillActivity.class);

        if (activity == null) {
            return session.encodeMsg(NetMsgId.joint_drill_2_sync_failed_ack);
        }

        // Parse request
        var req = JointDrill2SyncReq.parseFrom(message);

        // Store the run state the client just reached
        if (!activity.syncState(req.getFloor(), req.getBossHps(), req.getBossHpMaxes(), req.getTime(), req.getDamage(), req.getRecord().toArray())) {
            return session.encodeMsg(NetMsgId.joint_drill_2_sync_failed_ack);
        }

        return session.encodeMsg(NetMsgId.joint_drill_2_sync_succeed_ack);
    }

}
