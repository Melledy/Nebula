package emu.nebula.server.handlers;

import emu.nebula.net.NetHandler;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.StarTowerBuildGenerator.StarTowerBuildGeneratorReq;
import emu.nebula.proto.StarTowerBuildGenerator.StarTowerBuildGeneratorResp;
import emu.nebula.net.HandlerId;
import emu.nebula.game.tower.StarTowerBuild;
import emu.nebula.net.GameSession;

@HandlerId(NetMsgId.star_tower_build_generator_req)
public class HandlerStarTowerBuildGeneratorReq extends NetHandler {

    @Override
    public byte[] handle(GameSession session, byte[] message) throws Exception {
        // Parse request
        var req = StarTowerBuildGeneratorReq.parseFrom(message);
        
        // Generate build
        var change = session.getPlayer().getStarTowerManager().generateBuild(req);
        
        if (change == null) {
            return session.encodeMsg(NetMsgId.star_tower_build_generator_failed_ack);
        }
        
        // Get build from change info
        var build = (StarTowerBuild) change.getExtraData();
        
        // Build response
        var rsp = StarTowerBuildGeneratorResp.newInstance()
                .setChange(change.toProto())
                .setInfo(build.toProto());
        
        // Encode and send
        return session.encodeMsg(NetMsgId.star_tower_build_generator_succeed_ack, rsp);
    }

}