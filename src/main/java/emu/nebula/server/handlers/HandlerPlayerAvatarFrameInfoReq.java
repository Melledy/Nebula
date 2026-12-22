package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.UI32S;

@HandlerId(NetMsgId.player_avatar_frame_info_req)
public class HandlerPlayerAvatarFrameInfoReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Build response
        var rsp = UI32S.newInstance();

        for (int id : session.getPlayer().getInventory().getAllAvatarFrames()) {
            rsp.addValues(id);
        }

        // Encode and send
        return session.encodeMsg(NetMsgId.player_avatar_frame_info_succeed_ack, rsp);
    }

}
