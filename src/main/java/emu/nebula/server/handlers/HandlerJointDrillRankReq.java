package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.JointDrillRank.JointDrillRankInfo;
import emu.nebula.net.HandlerId;
import emu.nebula.Nebula;
import emu.nebula.game.activity.type.JointDrillActivity;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.joint_drill_rank_req)
public class HandlerJointDrillRankReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Get joint drill activity
        var activity = session.getPlayer().getActivityManager().getFirstActivity(JointDrillActivity.class);
        
        if (activity == null) {
            return session.encodeMsg(NetMsgId.joint_drill_rank_failed_ack);
        }
        
        var module = Nebula.getGameContext().getJointDrillModule();

        // Build response
        var rsp = JointDrillRankInfo.newInstance()
                .setLastRefreshTime(Nebula.getCurrentServerTime());
        
        // Get ranking
        var ranking = module.getRanking(activity.getId());
        var self = activity.getRankEntry();
        boolean hasSelfRank = self != null && self.getActivityId() == activity.getId() && self.getScore() > 0;
        
        int selfRank = 0;

        for (var entry : ranking) {
            if (hasSelfRank && self.getPlayerUid() == entry.getId()) {
                selfRank = entry.getRank();
            }

            rsp.addRank(entry);
        }
        
        // Include self row when the player has a score in this season
        if (hasSelfRank) {
            if (selfRank == 0) {
                selfRank = module.getRankPosition(self.getPlayerUid(), activity.getId()).rank();
            }

            rsp.setSelf(self.toProto().setRank(selfRank));
        }

        // Set total ranked count
        rsp.setTotal(module.getTotalRanked(activity.getId()));
        
        // Encode and send
        return session.encodeMsg(NetMsgId.joint_drill_rank_succeed_ack, rsp);
    }

}
