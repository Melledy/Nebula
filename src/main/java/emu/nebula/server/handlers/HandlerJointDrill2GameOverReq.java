package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.net.HandlerId;
import emu.nebula.game.activity.type.JointDrillActivity;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.joint_drill_2_game_over_req)
public class HandlerJointDrill2GameOverReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Get joint drill activity
        var activity = session.getPlayer().getActivityManager().getFirstActivity(JointDrillActivity.class);
        
        if (activity == null) {
            return session.encodeMsg(NetMsgId.joint_drill_2_game_over_failed_ack);
        }
        
        // Settle the loss using the last state the client synced
        var score = activity.settleLoss();
        
        if (score == null) {
            return session.encodeMsg(NetMsgId.joint_drill_2_game_over_failed_ack);
        }
        
        // Encode and send
        return session.encodeMsg(NetMsgId.joint_drill_2_game_over_succeed_ack, score.toProto());
    }

}
