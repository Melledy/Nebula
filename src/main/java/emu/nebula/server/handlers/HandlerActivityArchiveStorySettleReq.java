package emu.nebula.server.handlers;

import emu.nebula.net.GameSession;
import emu.nebula.net.HandlerId;
import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityArchiveStorySettle.ActivityArchiveStorySettleReq;

@HandlerId(NetMsgId.activity_archive_story_settle_req)
public class HandlerActivityArchiveStorySettleReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        var req = ActivityArchiveStorySettleReq.parseFrom(message);

        var change = session.getPlayer().getStoryManager().settleArchiveStory(
                req.getActivityId(),
                req.getMutableList(),
                req.getMutableEvidences()
        );

        if (change == null) {
            return session.encodeMsg(NetMsgId.activity_archive_story_settle_failed_ack);
        }

        session.getPlayer().getAchievementManager().handleClientEvents(req.getEvents());

        return session.encodeMsg(NetMsgId.activity_archive_story_settle_succeed_ack, change.toProto());
    }

}
