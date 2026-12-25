package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityArchiveStoryApply.ActivityArchiveStoryApplyReq;

@HandlerId(NetMsgId.activity_archive_story_apply_req)
public class HandlerActivityArchiveStoryApplyReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = ActivityArchiveStoryApplyReq.parseFrom(message);

        boolean success = session.getPlayer().getStoryManager().applyArchiveStory(
                req.getActivityId(),
                req.getStoryId(),
                req.getBuild()
        );

        if (!success) {
            return session.encodeMsg(NetMsgId.activity_archive_story_apply_failed_ack);
        }

        return session.encodeMsg(NetMsgId.activity_archive_story_apply_succeed_ack);
    }

}
