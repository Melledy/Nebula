package emu.nebula.game.activity;

import emu.nebula.Nebula;
import emu.nebula.game.GameContext;
import emu.nebula.game.GameContextModule;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;

import lombok.Getter;

@Getter
public class ActivityModule extends GameContextModule {
    private IntList activities;

    public ActivityModule(GameContext context) {
        super(context);
        this.activities = new IntArrayList();
        
        // Hardcode these activities for now
        // TODO make an activity json file to read activity ids from
        
        // ===== Standard Events =====
        
        // Beyond the dream
        //this.activities.add(1010201);
        //this.activities.add(1010203);
        //this.activities.add(1010204);
        
        // Christmas 2025
        //this.activities.add(2010101);
        //this.activities.add(2010103);
        //this.activities.add(2010104);
        
        // Miracle of a Flicker
        //this.activities.add(1010301);
        //this.activities.add(1010303);
        //this.activities.add(1010304);
        
        // Springseek Festival
        //this.activities.add(1010401);
        //this.activities.add(1010403);
        //this.activities.add(1010404);
        
        // Winter Requiem and the Trigger of Dawn
        //this.activities.add(1010501);
        //this.activities.add(1010503);
        //this.activities.add(1010504);
        
        // To My Dearest You
        //this.activities.add(1010601);
        //this.activities.add(1010603);
        //this.activities.add(1010604);
        
        // Solitary Waltz in Night's Embrace
        //this.activities.add(2010201);
        //this.activities.add(2010203);
        //this.activities.add(2010204);
        
        // Framing the Feelings Unseen
        //this.activities.add(1010701);
        //this.activities.add(1010703);
        //this.activities.add(1010704);
        
        // Heartbeat! Neo-Inspired Rhapsody
        //this.activities.add(1010801);
        //this.activities.add(1010803);
        //this.activities.add(1010804);
        
        // A Sandstorm of Gunfire
        //this.activities.add(1010901);
        //this.activities.add(1010903);
        //this.activities.add(1010904);
        
        // Checking In for A Cozy Summer
        //this.activities.add(2010301);
        //this.activities.add(2010303);
        //this.activities.add(2010304);
        
        // Surfing Splash: A Sparkling Holiday Adventure!
        //this.activities.add(1011001);
        //this.activities.add(1011003);
        //this.activities.add(1011004);
        
        // Go, My Lady! Training Handbook Plus!
        //this.activities.add(1011101);
        //this.activities.add(1011102);
        //this.activities.add(1011103);
        //this.activities.add(1011104);
        
        // A Monolith Too Far
        //this.activities.add(1011201);
        //this.activities.add(1011203);
        //this.activities.add(1011204);
        
        // Wholeness at Reunion's Dawn
        //this.activities.add(2010401);
        //this.activities.add(2010403);
        //this.activities.add(2010404);
        
        // The Brushstrokes of the Unknown
        //this.activities.add(1011301);
        //this.activities.add(1011302);
        //this.activities.add(1011303);
        //this.activities.add(1011304);
        
        // A Riot of Blooms, A Scent of Sweetbrew
        //this.activities.add(1011401);
        //this.activities.add(1011402);
        //this.activities.add(1011403);
        //this.activities.add(1011404);
        
        // Snowy Night Duel: Suspect X on the Enchanted Stage
        this.activities.add(2010501);
        this.activities.add(2010502);
        this.activities.add(2010503);
        this.activities.add(2010504);
        
        // ===== Joint Drills (Finale Echoing) =====
        // Register one season at a time (configured or latest started) so the client does not
        // list duplicate event entries or mix rankings across seasons.
        int drillSeason = context.getJointDrillModule().resolveSeason();

        if (drillSeason > 0) {
            this.activities.add(drillSeason);
            Nebula.getLogger().info("Joint Drill season {} registered.", drillSeason);
        }
        
        // ===== Etc Events =====
        
        // Trial activities
        this.activities.add(700136);
        this.activities.add(700137);
        
        // Tower defense activity
        //this.activities.add(102002); // Missing image on client - probably removed
        
        // Login events
        //this.activities.add(301011);  // Christmas 2025
        //this.activities.add(301012);  // Christmas 2025
        //this.activities.add(301031);  // Stellar Prelude
        //this.activities.add(301033);  // Price of the Star
        
        // Fatebound Stellar Deck
        //this.activities.add(800001); // Causes soft lock in event screen

        // Through Hostile Depths (beta)
        //this.activities.add(900001); // Causes soft lock in event screen
        
        // Trekker versus (broken)
        //this.activities.add(600001);
        
        // 1st anniversary
        //this.activities.add(301051);
        //this.activities.add(301052);
        //this.activities.add(301053);
        //this.activities.add(302001);
    }
    
}
