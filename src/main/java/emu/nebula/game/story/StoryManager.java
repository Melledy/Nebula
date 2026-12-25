package emu.nebula.game.story;

import java.util.HashMap;
import java.util.Map;

import dev.morphia.annotations.Entity;
import dev.morphia.annotations.Id;
import dev.morphia.annotations.PostLoad;
import emu.nebula.Nebula;
import emu.nebula.data.GameData;
import emu.nebula.database.GameDatabaseObject;
import emu.nebula.game.achievement.AchievementCondition;
import emu.nebula.game.activity.type.StoryActivity;
import emu.nebula.game.activity.type.StoryActivity.ActivityStoryInfo;
import emu.nebula.game.player.Player;
import emu.nebula.game.player.PlayerChangeInfo;
import emu.nebula.game.player.PlayerManager;
import emu.nebula.net.NetMsgId;
import emu.nebula.proto.ActivityStorySettleOuterClass.ActivityStorySettle;
import emu.nebula.proto.PlayerData.PlayerInfo;
import emu.nebula.proto.Public.ActivityStoryChapter;
import emu.nebula.proto.Public.HandbookInfo;
import emu.nebula.proto.Public.Story;
import emu.nebula.proto.Public.UseBuild;
import emu.nebula.proto.StorySett.StorySettle;
import emu.nebula.util.Bitset;
import it.unimi.dsi.fastutil.ints.Int2IntMap;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

import lombok.Getter;
import lombok.Setter;
import us.hebi.quickbuf.RepeatedInt;
import us.hebi.quickbuf.RepeatedMessage;

@Getter
@Entity(value = "story", useDiscriminator = false)
public class StoryManager extends PlayerManager implements GameDatabaseObject {
    @Id
    private int uid;
    
    private IntSet completedStories;
    private Int2IntMap completedSets;
    private IntSet evidences;
    
    // Note: Story options are seperate from regular story ids to save database space, since most stories do not have options
    private Map<Integer, StoryOptionLog> options;
    private Map<Integer, ArchiveChapterData> archiveChapters;
    
    // Current story
    private transient int storyId;
    
    @Deprecated // Morphia only
    public StoryManager() {
        
    }
    
    public StoryManager(Player player) {
        super(player);
        this.uid = player.getUid();
        this.completedStories = new IntOpenHashSet();
        this.completedSets = new Int2IntOpenHashMap();
        this.evidences = new IntOpenHashSet();
        this.options = new HashMap<>();
        this.archiveChapters = new HashMap<>();
        
        this.save();
    }
    
    public void apply(int idx) {
        this.storyId = idx;
    }
    
    public boolean hasNew() {
        if (this.getCompletedStories().size() < GameData.getStoryDataTable().size()) {
            return true;
        }
        
        if (this.getCompletedSets().size() < GameData.getStorySetSectionDataTable().size()) {
            return true;
        }
        
        return false;
    }

    public PlayerChangeInfo settle(RepeatedMessage<StorySettle> list, RepeatedInt evidences) {
        // Player change info
        var change = new PlayerChangeInfo();
        boolean updateHandbook = false;
        
        // Handle regular story
        for (var settle : list) {
            // Get story id
            int id = settle.getIdx();
            
            // Get story data
            var data = GameData.getStoryDataTable().get(id);
            if (data == null) continue;
            
            // Settle options
            // Important: Must be before the completion check as we need to do the same story multiple times to get all the endings
            this.settleOptions(settle);
            
            // Check if we already completed the story
            if (this.getCompletedStories().contains(id)) {
                continue;
            }
            
            // Complete story and get rewards
            this.getCompletedStories().add(id);
            
            // Add rewards
            this.getPlayer().getInventory().addItems(data.getRewards(), change);
            
            // Trigger any achievement/quests
            this.getPlayer().trigger(AchievementCondition.StoryClear, 1, id, 0);
            
            // Save to db
            Nebula.getGameDatabase().addToSet(this, this.getPlayerUid(), "completedStories", id);
        }
        
        // Handle evidences
        for (int id : evidences) {
            // Verify that evidence id exists
            var data = GameData.getStoryEvidenceDataTable().get(id);
            if (data == null) continue;
            
            // Sanity check
            if (this.getEvidences().contains(id)) {
                continue;
            }
            
            // Add evidence
            this.getEvidences().add(id);
            
            // Save to db
            Nebula.getGameDatabase().addToSet(this, this.getPlayerUid(), "evidences", id);
        }
        
        // Update handbook
        if (updateHandbook) {
            this.getPlayer().addNextPackage(
                NetMsgId.handbook_change_notify,
                this.getCgHandbook()
            );
        }
        
        // Clear current story
        this.storyId = 0;
        
        // Complete
        return change;
    }
    
    private void settleOptions(StorySettle settle) {
        // Init variables
        boolean changed = false;
        StoryOptionLog log = null;
        
        // Update
        if (settle.hasMajor()) {
            if (log == null) {
                log = getOptions().computeIfAbsent(settle.getIdx(), idx -> new StoryOptionLog());
            }
            
            if (log.settleMajor(settle.getMajor())) {
                changed = true;
            }
        }
        
        if (settle.hasPersonality()) {
            if (log == null) {
                log = getOptions().computeIfAbsent(settle.getIdx(), idx -> new StoryOptionLog());
            }
            
            if (log.settlePersonality(settle.getPersonality())) {
                changed = true;
            }
        }
        
        // Save to database if we changed anything
        if (changed) {
            Nebula.getGameDatabase().update(this, this.getPlayerUid(), "options." + settle.getIdx(), log);
        }
    }

    public PlayerChangeInfo settleSet(int chapterId, int sectionId) {
        // Player change info
        var changes = new PlayerChangeInfo();
        
        // Get story data
        var data = GameData.getStorySetSectionDataTable().get(sectionId);
        if (data == null) return changes;
        
        int sectionIndex = sectionId % 10;
        
        // Check if we already completed the story
        if (this.getCompletedSets().get(chapterId) >= sectionIndex) {
            return changes;
        }
        
        // Complete story and get rewards
        this.getCompletedSets().put(chapterId, sectionIndex);
        
        // Add rewards
        this.getPlayer().getInventory().addItems(data.getRewards(), changes);
        
        // Save to db
        Nebula.getGameDatabase().update(this, this.getPlayerUid(), "completedSets." + chapterId, sectionIndex);
        
        // Complete
        return changes;
    }
    
    // Handbook
    
    public HandbookInfo getCgHandbook() {
        var bitset = new Bitset();
        
        if (Nebula.getConfig().getServerOptions().unlockAllStoryCGs) {
            for (var data : GameData.getMainScreenCGDataTable()) {
                // Get handbook data
                var handbookData = GameData.getHandbookDataTable().get(data.getId());
                if (handbookData == null || handbookData.getType() != 3) {
                    continue;
                }
                
                // Set flag
                bitset.setBit(handbookData.getIndex());
            }
        }
        
        var handbook = HandbookInfo.newInstance()
                .setType(3)
                .setData(bitset.toByteArray());
        
        return handbook;
    }
    
    // Proto
    
    public void encodePlayerInfo(PlayerInfo proto) {
        var story = proto.getMutableStory();
        
        for (int storyId : this.getCompletedStories()) {
            var storyProto = Story.newInstance()
                    .setIdx(storyId);
            
            var storyOptions = this.getOptions().get(storyId);
            if (storyOptions != null) {
                storyOptions.encodeStoryProto(storyProto);
            }
            
            story.addStories(storyProto);
        }
        
        for (int id : this.getEvidences()) {
            story.addEvidences(id);
        }
    }
    
    // Archived Event Stories

    /** Accepts a chapter id (10104) or an activity id (1010402). Returns 0 if the chapter doesn't exist. */
    public int resolveArchiveChapterId(int id) {
        int chapterId = id > 100000 ? id / 100 : id;
        return GameData.getActivityStoryChapterDataTable().get(chapterId * 100 + 2) != null ? chapterId : 0;
    }

    private StoryActivity getLiveStoryActivity(int chapterId) {
        return this.getPlayer().getActivityManager().getActivity(StoryActivity.class, chapterId * 100 + 2);
    }

    public boolean hasArchiveStory(int chapterId, int storyId) {
        var chapter = this.archiveChapters.get(chapterId);
        return chapter != null && chapter.getStories().containsKey(storyId);
    }

    private void saveArchiveChapter(int chapterId, ArchiveChapterData chapter) {
        Nebula.getGameDatabase().update(this, this.getPlayerUid(), "archiveChapters." + chapterId, chapter);
    }

    public ActivityStoryChapter getArchiveChapterProto(int activityOrChapterId) {
        int chapterId = this.resolveArchiveChapterId(activityOrChapterId);
        if (chapterId == 0) {
            return null;
        }

        var data = this.archiveChapters.getOrDefault(chapterId, new ArchiveChapterData());
        var proto = data.toProto();

        // Merge in progress from the event if it is still running
        var active = this.getLiveStoryActivity(chapterId);
        if (active != null) {
            if (data.getBuildId() == 0) {
                proto.setBuild(UseBuild.newInstance().setBuildId(active.getBuildId()).setTypeValue(1));
            }

            for (int id : active.getEvidences()) {
                if (!data.getEvidences().contains(id)) {
                    proto.addEvidences(id);
                }
            }

            for (var info : active.getStories().values()) {
                if (!data.getStories().containsKey(info.getId())) {
                    proto.addStories(info.toProto());
                }
            }
        }

        return proto;
    }

    public boolean applyArchiveStory(int activityOrChapterId, int storyId, UseBuild build) {
        int chapterId = this.resolveArchiveChapterId(activityOrChapterId);
        var story = GameData.getActivityStoryDataTable().get(storyId);

        if (story == null || story.getChapterId() != chapterId) {
            return false;
        }

        if (build.getBuildId() != 0) {
            var chapter = this.archiveChapters.computeIfAbsent(chapterId, k -> new ArchiveChapterData());
            chapter.setBuildId(build.getBuildId());
            chapter.setBuildType(build.getTypeValue());
            this.saveArchiveChapter(chapterId, chapter);
        }

        return true;
    }

    public PlayerChangeInfo settleArchiveStory(int activityOrChapterId, Iterable<ActivityStorySettle> list, RepeatedInt evidences) {
        int chapterId = this.resolveArchiveChapterId(activityOrChapterId);
        if (chapterId == 0) {
            return null;
        }

        var change = new PlayerChangeInfo();
        var chapter = this.archiveChapters.computeIfAbsent(chapterId, k -> new ArchiveChapterData());
        var active = this.getLiveStoryActivity(chapterId);

        for (var settle : list) {
            var story = GameData.getActivityStoryDataTable().get(settle.getStoryId());
            if (story == null || story.getChapterId() != chapterId) {
                continue;
            }

            // The running event pays the same reward, so only pay if neither side has cleared this story
            boolean firstClear = !chapter.getStories().containsKey(story.getId())
                    && (active == null || !active.getStories().containsKey(story.getId()));
            var info = chapter.getStories().computeIfAbsent(story.getId(), ActivityStoryInfo::new);

            // Major choices are bit flags that accumulate over replays
            for (var option : settle.getMajor()) {
                int prev = info.getMajor() == null ? 0 : info.getMajor().get(option.getGroup());
                info.addMajor(option.getGroup(), prev | option.getChoice());
            }

            for (var option : settle.getPersonality()) {
                info.addPersonality(option.getGroup(), option.getChoice());
            }

            if (firstClear) {
                this.getPlayer().getInventory().addItems(story.getRewards(), change);
            }
        }

        for (int id : evidences) {
            chapter.getEvidences().add(id);
        }

        this.saveArchiveChapter(chapterId, chapter);

        return change;
    }

    // Database fixes
    
    @PostLoad
    public void onLoad() {
        // Simple flag to check if we need to save this manager to the database
        boolean save = false;
        
        // Create evidences/option data if we are missing them
        if (this.evidences == null) {
            this.evidences = new IntOpenHashSet();
            save = true;
        }
        
        if (this.options == null) {
            this.options = new HashMap<>();
            save = true;
        }

        if (this.archiveChapters == null) {
            this.archiveChapters = new HashMap<>();
            save = true;
        }
        
        // Save to database
        if (save) {
            this.save();
        }
    }

    @Getter
    @Setter
    @Entity(useDiscriminator = false)
    public static class ArchiveChapterData {
        private Map<Integer, ActivityStoryInfo> stories = new HashMap<>();
        private IntSet evidences = new IntOpenHashSet();
        private long buildId;
        private int buildType;

        public ActivityStoryChapter toProto() {
            var proto = ActivityStoryChapter.newInstance()
                    .setBuild(UseBuild.newInstance()
                            .setBuildId(this.buildId)
                            .setTypeValue(this.buildType > 0 ? this.buildType : 1));

            for (int id : this.evidences) {
                proto.addEvidences(id);
            }

            for (var info : this.stories.values()) {
                proto.addStories(info.toProto());
            }

            return proto;
        }
    }
}
