package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.InfinityTowerSeasonStageStarRewardReceive.InfinityTowerSeasonStageStarRewardReceiveReq;

@HandlerId(NetMsgId.infinity_tower_season_stage_star_reward_receive_req)
public class HandlerInfinityTowerSeasonStageStarRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Parse request
        var req = InfinityTowerSeasonStageStarRewardReceiveReq.parseFrom(message);

        // Claim star rewards
        var change = session.getPlayer().getInfinityTowerManager().claimStageStarRewards(req.getSeasonId(), req.getStageId());

        if (change == null) {
            return session.encodeMsg(NetMsgId.infinity_tower_season_stage_star_reward_receive_failed_ack);
        }

        // Encode and send
        return session.encodeMsg(NetMsgId.infinity_tower_season_stage_star_reward_receive_succeed_ack, change.toProto());
    }
}
