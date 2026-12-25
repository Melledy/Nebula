package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.Public.UI32;

@HandlerId(NetMsgId.activity_archive_story_info_req)
public class HandlerActivityArchiveStoryInfoReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = UI32.parseFrom(message);

        var proto = session.getPlayer().getStoryManager().getArchiveChapterProto(req.getValue());
        if (proto == null) {
            return session.encodeMsg(NetMsgId.activity_archive_story_info_failed_ack);
        }

        return session.encodeMsg(NetMsgId.activity_archive_story_info_succeed_ack, proto);
    }

}
