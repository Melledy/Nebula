package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityHistoryStoryApply.ActivityHistoryStoryApplyReq;

@HandlerId(NetMsgId.activity_history_story_apply_req)
public class HandlerActivityHistoryStoryApplyReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = ActivityHistoryStoryApplyReq.parseFrom(message);

        boolean success = session.getPlayer().getStoryManager().applyArchiveStory(
                req.getActivityId(),
                req.getStoryId(),
                req.getBuild()
        );

        if (!success) {
            return session.encodeMsg(NetMsgId.activity_history_story_apply_failed_ack);
        }

        return session.encodeMsg(NetMsgId.activity_history_story_apply_succeed_ack);
    }

}
