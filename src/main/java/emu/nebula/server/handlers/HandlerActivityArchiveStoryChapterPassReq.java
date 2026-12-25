package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityArchiveStoryChapterPass.ActivityArchiveStoryChapterPassReq;

@HandlerId(NetMsgId.activity_archive_story_chapter_pass_req)
public class HandlerActivityArchiveStoryChapterPassReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = ActivityArchiveStoryChapterPassReq.parseFrom(message);

        // Nothing sent to the client reports a passed chapter, so there is nothing to store
        if (session.getPlayer().getStoryManager().resolveArchiveChapterId(req.getChapterId()) == 0) {
            return session.encodeMsg(NetMsgId.activity_archive_story_chapter_pass_failed_ack);
        }

        return session.encodeMsg(NetMsgId.activity_archive_story_chapter_pass_succeed_ack);
    }

}
