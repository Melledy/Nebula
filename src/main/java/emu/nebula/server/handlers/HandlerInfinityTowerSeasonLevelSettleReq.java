package emu.nebula.server.handlers;

import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.InfinityTowerSeasonLevelSettle.InfinityTowerSeasonLevelSettleReq;
import emu.nebula.proto.InfinityTowerSeasonLevelSettle.InfinityTowerSeasonLevelSettleResp;

@HandlerId(NetMsgId.infinity_tower_season_level_settle_req)
public class HandlerInfinityTowerSeasonLevelSettleReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = InfinityTowerSeasonLevelSettleReq.parseFrom(message);

        // Settle level
        var change = session.getPlayer().getInfinityTowerManager().settleSeason(req.getSeasonId(), req.getScore(), req.getCostSeconds());
        
        if (change == null) {
            return session.encodeMsg(NetMsgId.infinity_tower_season_level_settle_failed_ack);
        }

        // Handle client events for achievements
        session.getPlayer().getAchievementManager().handleClientEvents(req.getEvents());

        // Build response
        var rsp = InfinityTowerSeasonLevelSettleResp.newInstance()
                .setChangeInfo(change.toProto());

        if (change.getExtraData() instanceof ItemParamMap rewards) {
            var templates = rsp.getMutableItemTpls();
            rewards.toItemTemplateStream().forEach(templates::addItems);
        }

        // Encode and send
        return session.encodeMsg(NetMsgId.infinity_tower_season_level_settle_succeed_ack, rsp);
    }
}
