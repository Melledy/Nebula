package emu.nebula.game.jointdrill;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import emu.nebula.Nebula;
import emu.nebula.data.GameData;
import emu.nebula.data.resources.JointDrillRankDef;
import emu.nebula.game.GameContext;
import emu.nebula.game.GameContextModule;
import emu.nebula.game.activity.type.JointDrillActivity;
import emu.nebula.game.inventory.ItemParamMap;
import emu.nebula.game.mail.GameMail;
import emu.nebula.game.player.Player;
import emu.nebula.proto.JointDrillRank.JointDrillRankData;

public class JointDrillModule extends GameContextModule {
    private static final int RANK_LIST_LIMIT = 50;
    private static final int MIN_RANK_DENOMINATOR = 100;
    private static final int SEASON_ID_PREFIX = 510000;

    private int cachedActivityId;
    private int totalRanked;
    private long nextUpdate;
    private List<JointDrillRankData> ranking;

    public record RankPosition(int rank, int total) {
    }
    
    public JointDrillModule(GameContext context) {
        super(context);
        this.nextUpdate = -1;
        this.ranking = new ArrayList<>();
    }
    
    /**
     * Season to run: the season id in the config (either full id like 510003 or short season
     * number like 3, if valid), or the newest season whose start time has already passed. Falls
     * back to the earliest season when every row is still in the future.
     */
    public static int resolveSeason() {
        int configured = Nebula.getConfig().getServerOptions().getFinaleEchoingSeasonId();

        if (configured > 0) {
            int seasonId = configured < 10000 ? SEASON_ID_PREFIX + configured : configured;

            if (GameData.getJointDrillControlDataTable().get(seasonId) != null
                    && GameData.getActivityDataTable().get(seasonId) != null) {
                return seasonId;
            }

            Nebula.getLogger().warn("Configured finaleEchoingSeasonId {} (resolved {}) was not found in JointDrillControl/Activity tables; falling back to automatic selection.", configured, seasonId);
        }

        long time = Nebula.getCurrentServerTime();

        int started = 0;
        long startedTime = -1;

        int any = 0;
        long anyTime = Long.MAX_VALUE;

        for (var control : GameData.getJointDrillControlDataTable().values()) {
            var data = GameData.getActivityDataTable().get(control.getId());

            if (data == null) {
                continue;
            }

            long start = data.getStartTimeSec();

            if (start > 0 && start <= time && start > startedTime) {
                started = control.getId();
                startedTime = start;
            }

            if (start > 0 && start < anyTime) {
                any = control.getId();
                anyTime = start;
            }
        }

        return started > 0 ? started : any;
    }

    public static long getChallengeStart(int seasonId) {
        var data = GameData.getActivityDataTable().get(seasonId);
        var control = GameData.getJointDrillControlDataTable().get(seasonId);

        if (data == null || control == null || data.getStartTimeSec() <= 0) {
            return 0;
        }

        return data.getStartTimeSec() + control.getDrillStartTime();
    }

    public static long getChallengeEnd(int seasonId) {
        long start = getChallengeStart(seasonId);
        var control = GameData.getJointDrillControlDataTable().get(seasonId);

        if (start <= 0 || control == null) {
            return 0;
        }

        return start + control.getDrillDurationTime();
    }

    public static boolean isSeasonEnded(int seasonId) {
        long end = getChallengeEnd(seasonId);

        return end > 0 && Nebula.getCurrentServerTime() > end;
    }

    /**
     * Bracket rewards for a player's rank out of totalRanked players.
     * Matches client logic: section = rank / max(totalRanked, 100), compared against RankLower
     * in basis points (1000 = top 10%, 10000 = top 100%).
     */
    public static ItemParamMap getRankRewards(int rank, int totalRanked) {
        if (rank <= 0 || totalRanked <= 0) {
            return null;
        }

        double sectionBps = (rank * 10000.0) / Math.max(totalRanked, MIN_RANK_DENOMINATOR);

        JointDrillRankDef best = null;

        for (var def : GameData.getJointDrillRankDataTable().values()) {
            if (sectionBps <= def.getRankLower() && (best == null || def.getRankLower() < best.getRankLower())) {
                best = def;
            }
        }

        return best != null ? best.getRewards() : null;
    }

    /**
     * Pay out a closed season once, by mail, using the player's final rank bracket.
     */
    public void checkSeasonPayout(Player player) {
        if (GameData.getJointDrillControlDataTable().size() == 0) {
            return;
        }

        // Reuse the activity's cached rank entry if present so claimedRewards cannot be overwritten
        // by a stale in-memory copy later in the same session.
        var activity = player.getActivityManager().getFirstActivity(JointDrillActivity.class);
        var entry = activity != null
                ? activity.getRankEntry()
                : Nebula.getGameDatabase().getObjectByUid(JointDrillRankEntry.class, player.getUid());

        if (entry == null || entry.getActivityId() <= 0 || entry.getScore() <= 0) {
            return;
        }

        int seasonId = entry.getActivityId();

        if (entry.getClaimedRewards().contains(seasonId)) {
            return;
        }

        // Don't pay out the active season while finaleEchoingForceOpen keeps it open
        if (activity != null && activity.getId() == seasonId && activity.isForceOpen()) {
            return;
        }

        if (!isSeasonEnded(seasonId)) {
            return;
        }

        var pos = this.getRankPosition(player.getUid(), seasonId);
        var rewards = getRankRewards(pos.rank(), pos.total());

        if (rewards == null || rewards.isEmpty()) {
            return;
        }

        var mail = new GameMail(
                "Trekker Association",
                "A Finale Echoing Ranking Rewards",
                "Your Rank: #" + pos.rank() + ".\nPlease check your rewards!"
        );

        for (var reward : rewards.int2IntEntrySet()) {
            mail.addAttachment(reward.getIntKey(), reward.getIntValue());
        }

        player.getMailbox().sendMail(mail);

        entry.getClaimedRewards().add(seasonId);
        entry.save();
    }

    private long getRefreshTime() {
        return Nebula.getConfig().getServerOptions().leaderboardRefreshTime * 1000L;
    }

    public synchronized void invalidateRanking() {
        this.nextUpdate = -1;
    }
    
    public synchronized List<JointDrillRankData> getRanking(int activityId) {
        this.ensureRankingFresh(activityId);
        return this.ranking;
    }

    public synchronized int getTotalRanked(int activityId) {
        this.ensureRankingFresh(activityId);
        return this.totalRanked;
    }

    private void ensureRankingFresh(int activityId) {
        if (this.cachedActivityId != activityId || System.currentTimeMillis() > this.nextUpdate) {
            this.updateRanking(activityId);
        }
    }
        
    /**
     * Final rank and total ranked players inside a season (only entries with score > 0).
     */
    public RankPosition getRankPosition(int playerUid, int activityId) {
        var entries = Nebula.getGameDatabase()
                .getObjects(JointDrillRankEntry.class, "activityId", activityId)
                .filter(e -> e.getScore() > 0)
                .toList();

        int myScore = 0;

        for (var entry : entries) {
            if (entry.getPlayerUid() == playerUid) {
                myScore = entry.getScore();
                break;
            }
        }

        if (myScore <= 0) {
            return new RankPosition(0, entries.size());
        }

        int better = 0;

        for (var entry : entries) {
            if (entry.getScore() > myScore) {
                better++;
            }
        }

        return new RankPosition(better + 1, entries.size());
    }

    // Cache ranking so we dont query the database too much
    private void updateRanking(int activityId) {
        this.ranking.clear();
        
        var ranked = Nebula.getGameDatabase()
                .getObjects(JointDrillRankEntry.class, "activityId", activityId)
                .filter(e -> e.getScore() > 0)
                .sorted(Comparator.comparingInt(JointDrillRankEntry::getScore).reversed())
                .toList();
        
        this.totalRanked = ranked.size();

        int limit = Math.min(ranked.size(), RANK_LIST_LIMIT);

        for (int i = 0; i < limit; i++) {
            var entry = ranked.get(i);
            entry.setRank(i + 1);
            this.ranking.add(entry.toProto());
        }
        
        this.cachedActivityId = activityId;
        this.nextUpdate = System.currentTimeMillis() + this.getRefreshTime();
    }
}
