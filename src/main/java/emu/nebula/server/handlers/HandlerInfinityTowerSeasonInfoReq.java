package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.InfinityTowerSeasonInfo.InfinityTowerSeasonInfoResp;

@HandlerId(NetMsgId.infinity_tower_season_info_req)
public class HandlerInfinityTowerSeasonInfoReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Build response
        var rsp = InfinityTowerSeasonInfoResp.newInstance();
        
        // Get season logs
        var logs = session.getPlayer().getInfinityTowerManager().getSeasonLogs();

        for (var seasonLog : logs.values()) {
            rsp.addSeasons(seasonLog.toProto());
        }

        // Encode and send
        return session.encodeMsg(NetMsgId.infinity_tower_season_info_succeed_ack, rsp);
    }
}
