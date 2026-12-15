
# How to balance

_This document explains how to adjust run/encounter generation, difficulty, enemies and 
related properties_

## Terminology
- **major difficulty:** <br />
    an integer $\geq 0$ describing the difficulty of an encounter/area/run. Enemies are chosen based
    on the major difficulty, so e.g. an encounter with major difficulty 2 could have one difficulty 2
    enemy or two difficulty 1 enemies.
    The major difficulty may be adjusted in the generation progress. For example, if there are
    difficult modifiers on an encounter, the major difficulty may be lowered by one.
- **unadjusted major difficulty:** <br />
    Like the major difficulty, but it is never adjusted during the generation progress. The unadjusted major
    difficulty of an encounter will always match the major difficulty of the area it was generated from.
    It is useful for controlling when certain elements (enemies, modifiers, etc.) unlock, e.g. when you
    want an enemy group to spawn only after the player has reached the second area. It controls which enemy groups or
    run/encounter modifiers are allowed to spawn, which rewards the player can get, which cards can
    appear in shops, etc.
- **minor difficulty** <br />
    a floating point number, where $0 < f < 2$. It can be understood as a multiplier, meaning a minor difficulty
    of 1 would leave the encounter unchanged, a difficulty less than one would make it easier, and a difficulty
    greater than one makes the encounter harder. It mainly affects how much health the enemy has, how much
    damage it deals and how much shield it can give itself. It does not affect special actions of
    enemies. The game uses the minor difficulty to counterbalance modifiers that make an encounter easier/harder,
    or to make encounters more difficult as the player gets near the end of a road. It can also increase the 
    difficulty of an encounter, when no difficult enough enemies are available
    (should only happen when major difficulty $> 12$).
- **enemy groups/variants** <br />
    each enemy group (e.g. "Witch", "Outlaw") consists of multiple variants (e.g. "Outlaw-1" or "Witch-2").
    Each variant of the group has associated difficulty. The encounter generator picks enemy variants so that
    the sum of their difficulties matches the major difficulty of the encounter. While the minor difficulty can
    only change enemies by modifying their health/damage, this system allows for more interesting changes as the
    major difficulty increases. For example, enemy variants can differ in all their properties, including e.g.
    special actions.


## run_generator_config.onj

This file contains most of the available configuration for the encounter/run generation.

It can be found at: ``assets/config/run_generator_config.onj`` <br />
schema file: ``assets/onjschemas/run_generator_config.onjschema``

### Configuring Run Modifiers

<br />

#### Run Modifier Pools:
onj key:
```onjschema
runModifierPools: [
    {
        majorDifficulty: int,
        modifierProbability: float,
        modifiers: string[]
    },
    ...
],
```
Run Modifier pools control what run modifiers a run of a given unadjusted major difficulty can have
and how likely they are.

Each pool is defined for a (unadjusted) major difficulty. If there isn't a pool for a certain difficulty,
the game will fall back onto the next lowest difficulty. <br />
`modifiers`: the modifiers available at this difficulty. <br />
`modifierProbability` (between 0 and 1): how likely a modifier is to spawn. The probability is rolled
n times, where n is the maximum amount of modifiers a run can have.

<br />

#### Increasing likelihood of a Run Modifier spawning in a biome:

onj key:
```onjschema
runModifierProbabilityIncreases: [
    {
        biome: string,
        makeMoreLikely: string[]
    },
    ...
],
```
`makeMoreLikely` is a list of all run modifiers that are more likely to appear in `biome`.
A modifier that appears once in the list is twice as likely to appear, if a modifier is added twice,
it is three times as likely to appear, etc.
This does **not** make a run more likely to have a modifier, it just makes a run that already gets a 
modifier more likely to get one out of the matching biome.

<br />

####  Blacklisting run modifier combinations

onj key:
```onjschema
runModifierBlacklist: string[][],
```
`runModifierBlacklist` is typically a list of pairs, but the arrays can have an arbitrary length.

If two run modifiers are in the same list, that means that they can never spawn together.

<br />

#### maximum amount of run modifiers

onj key:
```
runModifiersMax: int,
```

The maximum amount of modifiers a run can have.

<br />

### Configuring Run rewards

<br />

#### Run reward pools

onj key:
````onjschema
runRewardPools: [
    {
        majorDifficulty: Int,
        maxRewards: Int,
        rewardProbability: float,
        rewards: $RunReward[][] // 2-Dimensional Array!
    }
],
````
Reward pools control what and how many rewards a run of a given unadjusted major difficulty can have.

Each pool is defined for a (unadjusted) major difficulty. If there isn't a pool for a certain difficulty,
the game will fall back onto the next lowest difficulty. <br />
``maxRewards``: specifies how many rewards a run of a given difficulty can have. <br />
`rewardProbability`: (between 0 and 1): how likely it is that a reward is generated. The probability is rolled
``maxRewards`` times. <br />
``rewards``: The first dimension of the array specifies different types of rewards. The second specifies different
variants of the same reward. Each type of reward can only spawn once per run. For example, one type of reward
may be the Cash-Reward. Different variants of the Cash-Reward could specify different amounts of cash the player
when they complete the run. If a run already has a reward from the cash-group, it can't get a second one from the
same group, so a run with two cash rewards is impossible.

<br />

### Configuring Encounter modifier

<br />

#### Encounter Modifier pools

onj key:
````onjschema
encounterModifierPools: [
    {
        majorDifficulty: int,
        modifierProbability: float,
        maxModifiers: int,
        modifiers: string[]
    },
    ...
],
````
Encounter Modifier pools control what encounter modifiers an encounter of a given unadjusted major difficulty can have
and how likely they are.

Each pool is defined for a (unadjusted) major difficulty. If there isn't a pool for a certain difficulty,
the game will fall back onto the next lowest difficulty. <br />
`modifiers`: the modifiers available at this difficulty. <br />
``maxModifiers``: how many modifiers an encounter at this difficulty can have. <br />
`modifierProbability` (between 0 and 1): how likely a modifier is to spawn. The probability is rolled
``maxModifiers`` times. <br />
If an encounter already has encounter modifier (e.g. because a run modifier generated them), the probability
will only be rolled ``maxModifiers`` - n times, where n is the amount of modifiers already present.

<br />

####  Blacklisting encounter modifier combinations

onj key:
```onjschema
encounterModifierBlacklist: string[][],
```
`encounterModifierBlacklist` is typically a list of pairs, but the arrays can have an arbitrary length.

If two encounter modifiers are in the same list, that means that they can never spawn together.

<br />

### Enemy Spawn Configuration

<br />

#### Enemy Pools

onj key:
````onjschema
enemies: [
    {
        majorDifficulty: int,
        amount: int[2],
        allowedEnemies: string[],
    },
    ...
]
````
Enemy pools control what enemy groups can spawn at a given unadjusted major difficulty, and how many enemies an
encounter can have.

Each pool is defined for a (unadjusted) major difficulty. If there isn't a pool for a certain difficulty,
the game will fall back onto the next lowest difficulty. <br />
``amount``: a range of numbers, from which the amount of enemies is randomly picked. The lower bound must be at least
one, the upper bound must be at most three. <br />
``allowedEnemies``: A list of enemy groups that can spawn at the given unadjusted major difficulty.

<br />

#### Enemy - Configurations

onj key: 
````onjschema
allowedEnemyConfigurations: string[][]
````
This key specifies in what configurations enemies are allowed to appear in. Each entry in the array is an
array of one to three enemy groups, that can appear together. The Encounter Generator will only choose a 
configuration if all of its enemies are allowed to appear at the current difficulty, as defined in ``enemies``.

Enemy Configurations are selected using a point system, where each configuration receives a score and the one
with the highest score wins. If a configuration has distinct enemies, up to 100 bonus points are awarded. Also,
a customizable amount of points are awarded for enemies appearing in specific biomes. Also, a customizable
amount of random points are awarded to each configuration, to ensure that the theoretically "most optimal"
configuration is not picked every time.

<br />

#### Selecting Enemies

When the run is generated, the game decides what enemy **groups** appear in each encounter. What variants represent
the group and their minor difficulties are decided once the encounter actually starts. This allows scaling enemies
based on how many encounters have been started in the run before.

<br />

#### Enemy - Biome bonus points

onj key:
````onjschema
enemyProbabilityIncrease: [
    {
        enemy: string,
        biome: string,
        bonusPoints: int,
    },
    ...
],
````
Configures how many bonus points an enemy generates when they appear in a specific biome. <br />
``enemy`` is the name of an enemy group, not the variant!

<br />

#### Configuring the randomness of enemy selection

onj key:
````onjschema
enemyProbabilityRandomPoints: int,
````

Each enemy configuration will be awarded random points in the range from 0 to ``enemyProbabilityRandomPoints``.
If this property is set to 0, the enemy configurations will be perfectly deterministic. This will, however, result
in quite boring encounters, because the game will always pick the 'ideal' configuration, which will always be the same
under the same circumstances. Adding some randomness breaks this pattern up and allows less 'ideal' configurations to
be picked as well.

<br />

#### Configuring how the minor difficulty affects enemies

onj keys:
`````onjschema
enemyHealthAdjustment: float,
enemyDamageAdjustment: float,
`````

Both numbers are generally in the range from 0 to 1. <br />
These properties control how aggressively the health/damage of an enemy changes as the minor difficulty changes.
<br />
Changes to the health/damage are achieved by multiplying them with a specific factor. The factor is calculated with
this formula:
$1+\text{adjustment}\cdot(\text{minorDifficulty}-1)$

where ``adjustment`` is the either ``enemyHealthAdjustment`` or ``enemyDamageAdjustment``, based on the context.
The higher the adjustment-value, the more impact the minor difficulty has on the enemies.

#### Difficulty Scaling

onj key:
````onjschema
difficultyScaling: {
    limited: {
        encounterStartedScale: float,
        relativeMin: float,
        relativeMax: float,
        scaling: $DifficultyScaling,
    },
    constructed: {
        encounterStartedScale: float,
        relativeMin: float,
        relativeMax: float,
        scaling: $DifficultyScaling,
    },
}
````
The difficulty scaling can be configured separately for limited and constructed runs. <br />
``relativeMin`` is the adjustment at the start of the run, ``relativeMax`` is the adjustment at the end of the
run. All encounters between the start and the end will have a value between the two. The value is added to the minor
difficulty. <br />
``scaling`` dictates how the values of the encounters between the start and the end are calculated. There are currently
two options: 
- ``$LinearScaling``: difficulty increases linearly from the start to the end. Formula:
$(\text{max}-\text{min})\cdot\text{percent}+\text{min}$
- ``$PowerScaling``: difficulty stays low for most of the run and then increases sharply towards the end. This Scaling
    option takes an additional parameter ``power``. The higher the value of ``power``, the more pronounced this 
    behaviour will be. If power == 1, the scaling will be linear again. Formula:
$(\text{max}-\text{min})\cdot\text{percent}^\text{power}+\text{min}$

``encounterStartedScale``: This factor is multiplied with the amount of encounters that were already started this run
and then gets added to the total difficulty of an encounter, just before it begins.

<br />

## enemies.onj

This file configures which enemies exist, their properties and how they behave.

It can be found at: `assets/config/enemies.onj` <br />
schema file: ``assets/onjschemas/enemies.onjschema``

<br />

### Enemy Groups

onj key:
````onjschema
enemyGroups: [
    {
        groupName: string,
        variants: [
            {
                name: string,
                majorDifficulty: int
            },
            ...
        ]
    },
    ...
],
````

This array specifies what enemies groups and what variants they have. Each variant also specifies its difficulty.

### Modifying enemy variants

The file contains three variables with arrays of enemy variants, one for the Outlaw, the Pyro and the Witch. If a new
enemy variant is added here, it must also be added to its group in ``enemyGroups``.
<br />
Here are some important keys for balancing:
- ``baseHealth``: the health of the enemy (can be adjusted according to the minor difficulty)
- ``passives``: an array of status effects that the enemy has from the beginning of the encounter
- ``actions``: the actions the enemy can perform during the encounter

### Configuring the actions

Some important keys for balancing:
- `weight`: the higher the weight, the more probable the action is. The weight is an `EnemyActionValue`, which is
  evaluated every time when the next action is decided, which means it can vary based on conditions in the encounter.
- `action`: the action itself
- `overrideTitle`, `overrideDescription`, `overrideIcon`: actions typically, but not always, provide default titles,
  descriptions, and icons. These keys allow overriding these defaults, or set them if no defaults are present.
- `overrideSecondaryIcon`: like above. The secondary icon is displayed next to the primary icon, it typically
  indicates scaling damage.
- `selectionConditions`: An array of conditions which must all be true for the action to be selected. Can be used to
  create "last resort" actions that trigger below a certain health, only trigger actions if the player has status
  effects, change actions if the enemy is alone, etc. Keep in mind that conditions are checked when the action
  is selected, not when it is performed.
- `maxExecutions`: The maximum number of times this action can be performed.
- `variants`: An array of possible variants for the action. After the action was selected to be performed, the game
  selects a variant of the action to perform from this array. Each variant defines a `weight` key, configuring
  how likely the variant is. This `weight` key does not influence the probability of the action itself. Other than
  the `weight` key of the action, this key is an `int`, and cannot change during the encounter. Possible Variants are:
  - `$Normal`: The enemy displays the attack to the player and performs it normally.
  - `$Hidden`: The attack is only revealed after the player ends their turn.
  - `$DmgHybrid`: The enemy first performs a damage action before performing this action.
  - `$DmgCombo`: The enemy first performs a damage action before performing this action. If the player parries the
    damage completely, this action is skipped.

<br />

------------------
### Important:

These configurations do ***not*** affect special runs (like the tutorial) or progress runs. <br />
These runs are designed and configured manually. 
<br />
<br />
The files for these runs can be found here: <br />
``assets/maps/runs`` <br />
``assets/maps/static_maps``
