// PROTOTYPE - NOT FOR PRODUCTION
// Question: Fühlt sich das Schwingen zwischen den Hochhäusern schnell und frei genug an, dass man gern von Überfall zu Überfall fliegt?
// Date: 2026-12-05
// Every tuning value lives here, each with value, min, max and step. The game reads them live
// through tune.<name> (index.html); the tweak panel, an add-on, writes them back here.
window.CONFIG = {
  seed: 1, // every gameplay random call reads rng(), seeded from this (or ?seed= in the address)
  volume: { value: 0.5, min: 0, max: 1, step: 0.05 },

  // ---- Movement (metres, seconds) ----
  gravity: { value: 26, min: 10, max: 50, step: 1 },          // m/s²
  runSpeed: { value: 9, min: 4, max: 20, step: 0.5 },         // m/s on foot
  sprintSpeed: { value: 17, min: 8, max: 35, step: 0.5 },     // m/s with Shift
  jumpSpeed: { value: 12, min: 5, max: 25, step: 0.5 },       // m/s straight up
  airAccel: { value: 9, min: 0, max: 30, step: 0.5 },         // m/s² steering in the air
  airDrag: { value: 0.04, min: 0, max: 0.5, step: 0.01 },     // per second, horizontal

  // ---- Web swinging ----
  swingAhead: { value: 22, min: 5, max: 50, step: 1 },        // m ahead of the hero the anchor is looked for
  swingUp: { value: 26, min: 8, max: 60, step: 1 },           // m above the hero
  swingSearch: { value: 28, min: 5, max: 60, step: 1 },       // m: how far from that point a building may be
  swingMinAbove: { value: 6, min: 1, max: 20, step: 0.5 },    // m: anchor at least this far above the hero
  swingPump: { value: 15, min: 0, max: 40, step: 0.5 },       // m/s² push along the arc
  swingReel: { value: 2.5, min: 0, max: 10, step: 0.1 },      // m/s the web shortens while held
  swingMinRope: { value: 9, min: 3, max: 30, step: 0.5 },     // m shortest web
  swingMaxSpeed: { value: 62, min: 20, max: 120, step: 1 },   // m/s cap
  releaseUp: { value: 7, min: 0, max: 20, step: 0.5 },        // m/s added upward on release
  releaseBoost: { value: 1.12, min: 1, max: 1.6, step: 0.01 },// horizontal speed multiplier on release

  // ---- Zip, wall ----
  zipRange: { value: 75, min: 20, max: 150, step: 5 },        // m
  zipSpeed: { value: 55, min: 20, max: 120, step: 1 },        // m/s
  zipCost: { value: 10, min: 0, max: 50, step: 1 },           // web fluid
  climbSpeed: { value: 12, min: 3, max: 30, step: 0.5 },      // m/s up a wall
  climbSprint: { value: 22, min: 5, max: 45, step: 0.5 },     // m/s up a wall with Shift
  wallJump: { value: 11, min: 4, max: 25, step: 0.5 },        // m/s off a wall

  // ---- Web shots and fists ----
  webMax: { value: 100, min: 20, max: 200, step: 5 },         // web fluid
  webRegen: { value: 7, min: 0, max: 40, step: 0.5 },         // per second
  webCost: { value: 6, min: 0, max: 30, step: 1 },            // per shot
  webSpeed: { value: 95, min: 30, max: 200, step: 5 },        // m/s
  webRange: { value: 45, min: 10, max: 100, step: 1 },        // m auto-aim reach
  webCone: { value: 0.3, min: 0.05, max: 1, step: 0.01 },     // rad auto-aim cone
  punchRange: { value: 4.5, min: 1.5, max: 10, step: 0.1 },   // m (the hero lunges the gap)
  punchCooldown: { value: 0.32, min: 0.1, max: 1, step: 0.01 },// s
  dodgeTime: { value: 0.45, min: 0.1, max: 1, step: 0.01 },   // s untouchable
  dodgeSpeed: { value: 13, min: 4, max: 30, step: 0.5 },      // m/s
  dodgeCooldown: { value: 0.55, min: 0.1, max: 2, step: 0.05 },// s

  // ---- Health ----
  hpMax: { value: 100, min: 20, max: 300, step: 5 },
  hpRegenDelay: { value: 4, min: 0, max: 15, step: 0.5 },     // s after a hit
  hpRegen: { value: 7, min: 0, max: 40, step: 0.5 },          // per second

  // ---- Robberies (the challenge ramp) ----
  firstRobbery: { value: 22, min: 0, max: 120, step: 1 },     // s before the first alarm
  robberyCount: { value: 10, min: 1, max: 20, step: 1 },      // robberies before the boss
  robberyGap: { value: 4, min: 0, max: 30, step: 0.5 },       // s between robberies
  activateRange: { value: 55, min: 10, max: 150, step: 5 },   // m: gangsters notice the hero
  wrapDecay: { value: 0.35, min: 0, max: 3, step: 0.05 },     // web layers lost per second when not hit

  thugWrap: { value: 3, min: 1, max: 10, step: 1 },           // webs to wrap a Schläger
  thugHits: { value: 3, min: 1, max: 10, step: 1 },           // punches to drop one
  thugSpeed: { value: 4.6, min: 1, max: 10, step: 0.1 },      // m/s
  thugDamage: { value: 9, min: 0, max: 50, step: 1 },
  thugWindup: { value: 0.6, min: 0.2, max: 2, step: 0.05 },   // s telegraph

  shooterWrap: { value: 3, min: 1, max: 10, step: 1 },
  shooterFireEvery: { value: 1.9, min: 0.4, max: 6, step: 0.1 }, // s
  shooterRange: { value: 42, min: 10, max: 100, step: 1 },    // m
  bulletSpeed: { value: 36, min: 10, max: 100, step: 1 },     // m/s
  bulletDamage: { value: 7, min: 0, max: 40, step: 1 },

  bruteWrap: { value: 6, min: 2, max: 15, step: 1 },
  bruteHits: { value: 2, min: 1, max: 10, step: 1 },          // punches once wrapped
  bruteSpeed: { value: 3.2, min: 1, max: 10, step: 0.1 },
  bruteChargeSpeed: { value: 15, min: 5, max: 30, step: 0.5 },
  bruteDamage: { value: 20, min: 0, max: 60, step: 1 },
  bruteWindup: { value: 0.9, min: 0.3, max: 2, step: 0.05 },

  bossHp: { value: 100, min: 20, max: 400, step: 5 },
  bossWrap: { value: 10, min: 3, max: 30, step: 1 },          // webs to stun the boss
  bossStun: { value: 4, min: 1, max: 10, step: 0.5 },         // s
  bossPunch: { value: 2, min: 0, max: 20, step: 0.5 },        // damage per punch
  bossPunchStunned: { value: 9, min: 1, max: 40, step: 0.5 }, // damage per punch while stunned
  bossSlamDamage: { value: 22, min: 0, max: 60, step: 1 },
  bossChargeSpeed: { value: 17, min: 5, max: 40, step: 0.5 },

  // ---- Camera ----
  camDist: { value: 6.5, min: 3, max: 15, step: 0.1 },        // m behind
  camSpeedDist: { value: 0.07, min: 0, max: 0.3, step: 0.01 },// extra m per m/s
  fovBase: { value: 68, min: 45, max: 100, step: 1 },         // degrees
  fovSpeed: { value: 0.32, min: 0, max: 1, step: 0.01 },      // extra degrees per m/s
  mouseSens: { value: 0.0024, min: 0.0005, max: 0.01, step: 0.0001 },

  // ---- City life ----
  peds: { value: 90, min: 0, max: 300, step: 10 },
  cars: { value: 56, min: 0, max: 200, step: 4 },
};
