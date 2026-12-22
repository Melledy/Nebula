package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.DiscPromoteAuto.DiscPromoteAutoReq;
import emu.nebula.proto.DiscPromoteAuto.DiscPromoteAutoResp;
import emu.nebula.net.HandlerId;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.disc_promote_auto_req)
public class HandlerDiscPromoteAutoReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Parse request
        var req = DiscPromoteAutoReq.parseFrom(message);
        
        // Get disc
        var disc = session.getPlayer().getCharacters().getDiscById(req.getDiscId());
        
        if (disc == null) {
            return session.encodeMsg(NetMsgId.disc_promote_auto_failed_ack);
        }
        
        // Fast promote disc
        var params = ItemParamMap.fromTemplates(req.getItems());
        var change = disc.promoteAuto(params);
        
        if (change == null) {
            return session.encodeMsg(NetMsgId.disc_promote_auto_failed_ack);
        }
        
        // Create response
        var rsp = DiscPromoteAutoResp.newInstance()
                .setChange(change.toProto())
                .setPhase(disc.getPhase())
                .setLevel(disc.getLevel())
                .setExp(disc.getExp());
        
        return session.encodeMsg(NetMsgId.disc_promote_auto_succeed_ack, rsp);
    }

}