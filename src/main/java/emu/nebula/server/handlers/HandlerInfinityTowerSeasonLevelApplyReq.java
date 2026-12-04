package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.InfinityTowerSeasonLevelApply.InfinityTowerSeasonLevelApplyReq;

@HandlerId(NetMsgId.infinity_tower_season_level_apply_req)
public class HandlerInfinityTowerSeasonLevelApplyReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Parse request
        var req = InfinityTowerSeasonLevelApplyReq.parseFrom(message);

        // Apply
        var success = session.getPlayer().getInfinityTowerManager().applySeason(
            req.getSeasonId(),
            req.getStageId(),
            req.getLevelId(),
            req.getUseBuild().getBuildId(),
            req.getUseBuild().getTypeValue()
        );

        if (!success) {
            return session.encodeMsg(NetMsgId.infinity_tower_season_level_apply_failed_ack);
        }
        
        // Encode and send
        return session.encodeMsg(NetMsgId.infinity_tower_season_level_apply_succeed_ack);
    }
}
