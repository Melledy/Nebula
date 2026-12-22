package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.CharAdvanceAuto.CharAdvanceAutoReq;
import emu.nebula.proto.CharAdvanceAuto.CharAdvanceAutoResp;
import emu.nebula.net.HandlerId;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.char_advance_auto_req)
public class HandlerCharAdvanceAutoReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Parse request
        var req = CharAdvanceAutoReq.parseFrom(message);
        
        // Get character
        var character = session.getPlayer().getCharacters().getCharacterById(req.getCharId());
        
        if (character == null) {
            return session.encodeMsg(NetMsgId.char_advance_auto_failed_ack);
        }
        
        // Fast advance character
        var params = ItemParamMap.fromTemplates(req.getItems());
        var change = character.advanceAuto(params);
        
        if (change == null) {
            return session.encodeMsg(NetMsgId.char_advance_auto_failed_ack);
        }
        
        // Create response
        var rsp = CharAdvanceAutoResp.newInstance()
                .setChange(change.toProto())
                .setLevel(character.getLevel())
                .setExp(character.getExp())
                .setAdvance(character.getAdvance());
        
        return session.encodeMsg(NetMsgId.char_advance_auto_succeed_ack, rsp);
    }

}