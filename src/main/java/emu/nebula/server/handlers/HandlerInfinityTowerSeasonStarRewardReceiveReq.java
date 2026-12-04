package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.InfinityTowerSeasonStarRewardReceive.InfinityTowerSeasonStarRewardReceiveReq;

@HandlerId(NetMsgId.infinity_tower_season_star_reward_receive_req)
public class HandlerInfinityTowerSeasonStarRewardReceiveReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Parse request
        var req = InfinityTowerSeasonStarRewardReceiveReq.parseFrom(message);

        // Claim rewards
        var change = session.getPlayer().getInfinityTowerManager().claimSeasonStarRewards(req.getSeasonId());

        if (change == null) {
            return session.encodeMsg(NetMsgId.infinity_tower_season_star_reward_receive_failed_ack);
        }

        // Encode and send
        return session.encodeMsg(NetMsgId.infinity_tower_season_star_reward_receive_succeed_ack, change.toProto());
    }
}
