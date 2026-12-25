package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.UI32S;
import emu.nebula.net.HandlerId;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.player_music_set_req)
public class HandlerPlayerMusicSetReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Parse request
        var req = UI32S.parseFrom(message);
        
        // Set music list
        boolean success = session.getPlayer().setMusicList(req.getValues());
        
        if (success == false) {
            return session.encodeMsg(NetMsgId.player_music_set_failed_ack);
        }
        
        // Encode and send
        return session.encodeMsg(NetMsgId.player_music_set_succeed_ack);
    }

}
