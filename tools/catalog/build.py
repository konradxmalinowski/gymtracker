#!/usr/bin/env python3
"""Merges the exercise databases into app/src/main/assets/exercises.catalog.json.

    python3 tools/catalog/build.py BASE.json SOURCES_DIR

BASE.json is catalogue version 2 (873 rows from free-exercise-db); its slugs and rows are kept, so favourites and
history survive. SOURCES_DIR holds the downloads listed in tools/catalog/README.md. Polish names and hand-picked
duplicates are in names.tsv: source, original name, Polish name (or "=name" for a duplicate, "-" to leave out),
optional corrected English name.
"""
import collections
import json
import pathlib
import re
import sys

HERE = pathlib.Path(__file__).resolve().parent
ASSETS = HERE.parent.parent / 'app/src/main/assets'
VERSION = '3'

SYNONYMS = [(re.compile(a), b) for a, b in [
    (r'body ?-?weight|body only', ' '), (r'\bdb\b', 'dumbbell'), (r'\bbb\b', 'barbell'), (r'\bkb\b', 'kettlebell'),
    (r'pull ?-?downs?', 'pulldown'), (r'push ?-?downs?', 'pushdown'), (r'push ?-?ups?', 'pushup'), (r'pull ?-?ups?', 'pullup'),
    (r'chin ?-?ups?', 'chinup'), (r'sit ?-?ups?', 'situp'), (r'step ?-?ups?', 'stepup'), (r'dead ?-?lifts?', 'deadlift'),
    (r'kick ?-?backs?', 'kickback'), (r'\be ?-?z\b( ?-?curl)?( bar)?|\bez ?-?bar', 'ezbar'), (r'fly(e?s)?\b|flies|flyes', 'fly'),
    (r'cross ?-?over', 'crossover'), (r'skull ?-?crushers?', 'skullcrusher'), (r'pull ?-?overs?', 'pullover'),
    (r'\bsmith( machine)?', 'smith'), (r'\b(lever|leverage|machine)\b', 'machine'),
    (r'exercise ball|stability ball|swiss ball', 'stabilityball'), (r'resistance bands?|\bbands?\b|\bbanded\b', 'band'),
    (r'\b(one|single) ?-?(arm|leg|hand)(ed)?', r'one\2'), (r'triceps', 'tricep'), (r'biceps', 'bicep'), (r'calves', 'calf'),
    (r'close ?-?grip', 'closegrip'), (r'wide ?-?grip', 'widegrip'), (r'bent ?-?over', 'bentover'), (r'\bmedium grip\b', ' '),
]]
STOP = set('the a an with on of to and in from using for your v version variation style exercise male female'.split())
GEAR = {'barbell': 'barbell', 'dumbbell': 'dumbbell', 'cable': 'cable', 'machine': 'machine', 'smith': 'smith', 'kettlebell': 'kettlebell', 'band': 'band', 'ezbar': 'ezbar', 'stabilityball': 'ball'}
BASE_GEAR = {'body only': '', 'kettlebells': 'kettlebell', 'bands': 'band', 'e-z curl bar': 'ezbar', 'exercise ball': 'ball', 'other': '', None: ''}


def tokens(name):
    n = name.lower().replace('_', ' ').replace("'", '').replace('í', 'i').replace('45в°', '45')
    n = re.sub(r'\bv\. ?\d|\((male|female|left|right)\)|yoga exercise:|\b(left|right)$|variation (two|three|one)', ' ', n)
    n = re.sub(r'\balternat(e|ing)\b', 'alternating', n)
    n = re.sub(r'\bsitting\b', 'seated', n)
    n = re.sub(r'\bsupine\b', 'lying', n)
    n = re.sub(r'\brevers(e|ed) ?-?grip\b|\bunderhand( grip)?\b', 'underhand', n)
    if 'curl' in n and not re.search('leg|hamstring|wrist', n):
        n = re.sub(r'\bbiceps?\b', ' ', n)
    if re.search('pull[ -]?down', n):
        n = re.sub(r'\blats?\b', ' ', n)
    for pattern, replacement in SYNONYMS:
        n = pattern.sub(replacement, n)
    words = re.findall('[a-z0-9]+', n)
    return [w[:-1] if len(w) > 3 and w.endswith('s') and not w.endswith('ss') else w for w in words if w not in STOP]


def key(name, gear):
    """Same words in any order with the same equipment means the same exercise."""
    words = tokens(name)
    found = {GEAR[w] for w in words if w in GEAR} or {gear or ''}
    return frozenset(w for w in words if w not in GEAR), frozenset(found)


def gear_of(text):
    return next((GEAR[w] for w in tokens(text) if w in GEAR), '')


# ---- fields ----

MUSCLES = {
    'abs': 'abdominals', 'core': 'abdominals', 'obliques': 'abdominals', 'abdominals': 'abdominals', 'rectus abdominis': 'abdominals',
    'transversus abdominis': 'abdominals', 'lower abs': 'abdominals', 'serratus anterior': 'chest', 'diaphragm': 'abdominals', 'hip flexors': 'quadriceps',
    'abductors': 'abductors', 'gluteus medius': 'abductors', 'gluteus minimus': 'abductors', 'adductors': 'adductors', 'hip adductors': 'adductors',
    'inner thighs': 'adductors', 'groin': 'adductors', 'glutes': 'glutes', 'gluteus maximus': 'glutes', 'quads': 'quadriceps', 'quadriceps': 'quadriceps',
    'rectus femoris': 'quadriceps', 'hamstrings': 'hamstrings', 'hamstring complex': 'hamstrings', 'calves': 'calves', 'gastrocnemius': 'calves',
    'soleus': 'calves', 'ankles': 'calves', 'ankle stabilizers': 'calves', 'feet': 'calves', 'shins': 'calves', 'tibialis': 'calves', 'tibialis anterior': 'calves',
    'chest': 'chest', 'pectorals': 'chest', 'upper chest': 'chest', 'pectoralis major': 'chest', 'pectoralis minor': 'chest', 'pecs clavicular': 'chest',
    'pecs sternocostal': 'chest', 'lats': 'lats', 'latissimus dorsi': 'lats', 'teres major': 'lats', 'back': 'middle back', 'upper back': 'middle back',
    'middle back': 'middle back', 'rhomboids': 'middle back', 'traps middle': 'middle back', 'traps lower': 'middle back', 'spine': 'lower back', 'lower back': 'lower back',
    'erector spinae': 'lower back', 'quadratus lumborum': 'lower back', 'traps': 'traps', 'trapezius': 'traps', 'traps upper': 'traps',
    'levator scapulae': 'neck', 'neck': 'neck', 'neck extensors': 'neck', 'neck flexors': 'neck', 'sternocleidomastoid': 'neck', 'shoulders': 'shoulders',
    'delts': 'shoulders', 'deltoid': 'shoulders', 'deltoids': 'shoulders', 'rear deltoids': 'shoulders', 'delt anterior': 'shoulders', 'delt posterior': 'shoulders',
    'delt lateral': 'shoulders', 'rotator cuff': 'shoulders', 'biceps': 'biceps', 'biceps brachii': 'biceps', 'biceps long head': 'biceps', 'biceps short head': 'biceps',
    'brachialis': 'biceps', 'triceps': 'triceps', 'triceps brachii': 'triceps', 'triceps long head': 'triceps', 'triceps lateral head': 'triceps',
    'triceps medial head': 'triceps', 'forearms': 'forearms', 'brachioradialis': 'forearms', 'wrist flexors': 'forearms', 'wrist extensors': 'forearms',
    'wrists': 'forearms', 'hands': 'forearms', 'grip muscles': 'forearms', 'obliques external': 'abdominals', 'gluteus': 'glutes',
    'abs / core': 'abdominals', 'legs quads': 'quadriceps', 'legs hamstrings': 'hamstrings', 'forearms front': 'forearms', 'rectus abdominis lower': 'abdominals',
    'lower rectus abdominis': 'abdominals', 'back full': 'middle back', 'gastrocnemius calves': 'calves', 'rectus abdominis upper': 'abdominals',
    'anterior deltoid': 'shoulders', 'shoulder stabilizers': 'shoulders', 'shoulders front': 'shoulders', 'shoulders rear': 'shoulders', 'scapulae': 'middle back',
    'transverse abdominis': 'abdominals', 'upper pectoralis': 'chest', 'chest upper': 'chest', 'trapezius middle': 'middle back', 'back upper': 'middle back',
    'back stretching': 'lower back', 'adductors inner thigh': 'adductors', 'legs': 'quadriceps', 'cardiovascular system': 'quadriceps', 'cardio': 'quadriceps', 'full body': 'quadriceps',
}
BODY_PARTS = {
    'quadriceps': 'legs', 'hamstrings': 'legs', 'calves': 'legs', 'glutes': 'legs', 'adductors': 'legs', 'abductors': 'legs', 'shoulders': 'shoulders',
    'abdominals': 'core', 'chest': 'upper', 'neck': 'upper', 'triceps': 'arms', 'biceps': 'arms', 'forearms': 'arms', 'lats': 'back', 'middle back': 'back',
    'lower back': 'back', 'traps': 'back',
}
# First match wins, so "bench + dumbbell" is a dumbbell exercise.
EQUIPMENT = [
    ('e-z curl bar', r'\bez\b|e-z'), ('barbell', r'barbell|landmine|trap.bar'), ('dumbbell', 'dumbbell'), ('kettlebells', 'kettlebell'), ('cable', 'cable'),
    ('machine', r'machine|leverage|sled|stationary bike|elliptical|cardio|bicycle|ergometer'), ('bands', 'band'), ('medicine ball', 'medicine'),
    ('exercise ball', 'stability ball|exercise ball'), ('foam roll', r'foam|^roller'),
    ('other', r'other|suspension|weighted|rope|wheel|bosu|tire|hammer|plate|box|towel|slider|backpack|dowel|wrist|sandbag|ring|ab wheel|pole'),
    ('body only', r'body|assisted|pull.up bar|dip|bench|chair|wall'),
]
FROM_NAME = [
    ('foam roll', r'\bsmr\b|foam roll|^roller (?!.*(saw|crunch))'), ('kettlebells', 'kettlebell'), ('dumbbell', 'dumbbell'), ('e-z curl bar', r'\bez\b'),
    ('barbell', 'barbell'), ('cable', r'\bcable\b'), ('medicine ball', 'medicine ball'), ('exercise ball', 'exercise ball|stability ball|swiss ball'),
    ('bands', r'resistance band|elastic|\bband\b(?! stretch)'), ('machine', 'machine|stationary bike|treadmill'),
    ('other', r'\btrx\b|suspen|\bring\b|fingerboard|hangboard|weight plate'),
]
HOLD = re.compile(r'stretch|\bholds?\b|isometric|\bsmr\b|foam.roll|\bposes?\b|planche( lean)?$|front lever$|back lever|handstand$|headstand|l-?sit\b(?!.*pull)|\bhang$|hang stretch|maltese$|^flag$|half lotus|frog stand|elbow lever|sphinx|hercules|^roller (back|hip|side|seated|body)|(side |forearm |front |reverse |weighted front |spider |cat |spiderman )plank$|plank on elbows|breathing|pigeon|downward|upward facing|march|v-sit on|horse stance|jump rope(?!.*(row|pull))|skipping|jog|battle ropes|training|session|cardio|drill|butterfly yoga|elevator|quick feet|high knees?$')
DISTANCE = re.compile(r'\brun(ning)?\b|sprints|\bwalk(ing)?( fast)?$|swim|cycling|rowing machine|skierg|\bskiing|elliptical|stationary bike|bike|treadmill|wheel run|rowing|bronco|hands bike|crawl$|carry|elephant')
CARDIO = re.compile(r'\brun(ning)?\b|jog|cardio|swim|(?<!bi)cycl|hiking|bike|elliptical|rowing machine|skierg|skiing|snowboard|treadmill|stepmill|climbing stairs|jump rope(?! (face|row))|skipping|boxing|hiit|battle ropes|^walking( fast)?$|jumping jack|step jack|jack jump|climbing|high knees$|butt kicks|aerobics')
STRETCH = re.compile(r'stretch|\bsmr\b|foam.roll|\bpose\b|mobility|pigeon|circles|rotations? for|sphinx|lotus|yoga|^roller (?!body)|cars\)|downward|upward facing')
PLYO = re.compile(r'\b(jumps?|hops?|plyo|explosive|clap|bound|throw|slam|depth|jumping)\b')
COMPOUND = re.compile(r'press(?!down)|squat|deadlift|\brow|pull-?up|chin-?up|\bdips?\b|lunge|push-?up|clean|snatch|thruster|step-?up|pull-?down|muscle|swing|burpee|thrust|get.?up|jerk', re.I)
ISOLATION = re.compile(r'curl|raise|extension|fly|flye|kickback|crunch|shrug|pushdown|adduct|abduct|rotation|pullover|sit-?up', re.I)
PULL = re.compile(r'curl|\brow|pull|chin|deadlift|shrug|clean|snatch|crunch|sit-?up|reverse fly|rear|swing', re.I)
PUSH = re.compile(r'press|push|dip|squat|lunge|extension|raise|calf|thrust|bridge|step|jump|fly|pushdown|kickback', re.I)

SMALL = set('a an and at for from in of on or the to with behind over across between'.split())
FIXES = [
    (r'в°|°', '°'), (r'\bv\. ?\d\b', ''), (r'\((male|female)\)|\bmale$', ''), (r'\blever\b(?=.*(row|press|curl|pull|dip|shrug|calf|crunch|fly|twist|hip|good|chin|grip|hands))(?!^front|^back)', 'machine'),
    (r'\brevers\b', 'reverse'), (r'rollerout', 'rollout'), (r'rollerer', 'roller'), (r'\bsitted\b', 'seated'), (r'\bpeacher\b', 'preacher'), (r'brazillian', 'brazilian'),
    (r'curtsey', 'curtsy'), (r'\bsz-bar\b', 'EZ bar'), (r'_', ' '), (r'\s+-\s+\(', ' ('), (r'\s+', ' '),
]
KEEP_CASE = {'trx': 'TRX', 'ez': 'EZ', 'ez-bar': 'EZ-Bar', 'ez-barbell': 'EZ Barbell', 'jm': 'JM', 'bosu': 'BOSU', 'v-bar': 'V-Bar', 't-bar': 'T-Bar', 'smr': 'SMR', 'v': 'V', 'l': 'L', 't': 'T'}


def english(name):
    if re.search('[A-Z]', name):
        return name.replace('в°', '°').strip()
    n = name.replace('45в°', '45°')
    for a, b in FIXES:
        n = re.sub(a, b, n)
    out = []
    for i, word in enumerate(n.strip().split(' ')):
        bare = word.strip('(),')
        if bare in KEEP_CASE:
            word = word.replace(bare, KEEP_CASE[bare])
        elif i == 0 or bare not in SMALL:
            word = re.sub(r'(^|[(\-/])([a-z])', lambda m: m.group(1) + m.group(2).upper(), word)
        out.append(word)
    return ' '.join(out)


def muscles(names):
    out = []
    for name in names:
        n = re.sub(r'\s+', ' ', re.sub(r'[_–()-]', ' ', name.lower())).strip().replace('abs / core', 'abs')
        slug = MUSCLES.get(n)
        if slug is None:
            if n not in ('other', 'stretching'):
                UNKNOWN[n] += 1
        elif slug not in out:
            out.append(slug)
    return out


UNKNOWN = collections.Counter()


def steps(text):
    """Turns a free-text description into steps: drops headings and list numbers, keeps the sentences."""
    out = []
    for line in re.split(r'\n+', text or ''):
        line = re.sub(r'[*#`]+', '', line).strip()
        line = re.sub(r'^(\d+[.)]|[-•–])\s*', '', line)
        line = re.sub(r'\s*[–—]\s*', ', ', line).strip()
        if len(line) > 12 and not line.endswith(':'):
            out.append(line)
    return out


def load(path):
    data = json.loads(path.read_text())
    return data if isinstance(data, list) else max((v for v in data.values() if isinstance(v, list)), key=len)


def no_dash(text):
    return re.sub(r'\s+[–—]\s+|\s*—\s*', ', ', text).replace('–', '-').strip()


def item(name, gear, primary, secondary=(), aliases=(), equipment='', text=(), **facts):
    return dict(name=name, gear=gear, aliases=list(aliases), primary=muscles(primary), secondary=muscles(secondary), equipment=equipment.lower(), steps=[no_dash(s) for s in text if s.strip()], facts=facts)


def sources(root):
    for e in load(root / 'exercise-database-movekit-dev/data/exercises.json'):
        gear = [g.lower() for g in e['equipment']]
        yield 'mk', item(e['name'], gear_of(' '.join(gear)), e['primaryMuscles'], e['secondaryMuscles'], e['aliases'], ' '.join(gear), level=e['difficulty'], mechanic=e['mechanic'], force=e['forceType'], slug=e['slug'],
                         patterns=[p.lower() for p in e['movementPattern']])
    for e in load(root / 'exercises-library-plataformafitness/data/exercises.json'):
        yield 'plat', item(e['name'], gear_of(e['equipment']), [e['target']], e['secondary_muscles'], [], e['equipment'], e['instruction_steps']['en'], category='cardio' if e['category'] == 'cardio' else None)
    for e in load(root / 'exercises-db-kinetic-place/en/exercises.json'):
        gear = ' '.join(g['name'] for g in e['equipment'])
        by = lambda t: [m['slug'] for m in e['muscleGroups'] if m['type'] == t]
        yield 'kin', item(e['name'], gear_of(gear), by('primary'), by('secondary'), [], gear, e['instructions'], level=e['difficultyLevel'], mechanic=e['mechanics'], force=e['forceType'],
                          category='olympic weightlifting' if e['category'] == 'olympicWeightlifting' else e['category'])
    for e in load(root / 'open-exercisedb-Glowupp-app/exercises.json'):
        gear = ' '.join(e['equipment'])
        level = 'beginner' if e['difficulty'] <= 3 else 'intermediate' if e['difficulty'] <= 6 else 'expert'
        gear = '' if gear == 'weights' else gear
        yield 'glow', item(e['name'].replace('_', ' '), gear_of(' '.join(e['equipment'])), [e['primary_muscle']], e['secondary_muscles'], [], gear, [e['description'], *e['execution_tips']], level=level)
    for e in json.loads((root / 'oedb.json').read_text()):
        if e['en']:
            by = lambda t: [m['id'] for m in e['muscles'] if m['role'] == t]
            tracking = {'time': 'duration', 'distance_time': 'distance_duration', 'time_weight': 'weighted_duration'}.get(e['tracking_type'], e['tracking_type'])
            category = {'mobility': 'stretching', 'stretch': 'stretching', 'plyometric': 'plyometrics', 'cardio': 'cardio'}.get(e['modality'], 'strength')
            yield 'oedb', item(e['en']['name'], gear_of(e['primary_equipment'] or ''), by('primary'), by('secondary'), e['en'].get('aliases') or [], (e['primary_equipment'] or '').replace('_', ' '), steps(e['en']['description']),
                               level={'advanced': 'expert'}.get(e['difficulty'], e['difficulty']), mechanic=e['mechanic'], category=category, tracking=tracking)


# Rows that arrive without any muscle.
MAIN_MUSCLE = {
    'Barbell Decline Shrug': 'traps', 'Behind Neck Press Resistance Band Cable': 'shoulders', 'Bodyweight Knee Thrust': 'quadriceps', 'Bodyweight Standing Military Press': 'shoulders',
    'Calf Raise Clap': 'calves', 'Cluster': 'quadriceps', 'Dips between Chairs': 'triceps', 'Dumbbell Hang Power Clean': 'traps', 'Dumbbell Kneeling Hold to Stand Clean Grip': 'quadriceps',
    'Dumbbell One Arm Floor Press': 'triceps', 'Dumbbell Swing': 'glutes', 'Half Burpees': 'quadriceps', 'Half Lotus': 'glutes', 'Headstand': 'shoulders', 'Jogging': 'quadriceps',
    'Jump Rope Alternating Foot': 'calves', 'Jump Rope Double Bounce': 'calves', 'Kettlebell Glute Bridge': 'glutes',
}


REPS, TIME, LOAD, LOAD_TIME = 'bodyweight_reps', 'duration', 'weight_reps', 'weighted_duration'
# Where the wording misleads the rules in row().
TRACKING = {
    'Cossack Squat': REPS, 'Romanian Deadlift Hamstring Sweeps': REPS, 'Bodyweight Spinal Jefferson Curl': REPS, 'Bodyweight Squat to Stand': REPS,
    'Quadruped Arm and Leg Raise (Bird Dog)': REPS, 'Roller Body Saw': REPS, 'Roller Reverse Crunch': REPS, 'Lying Hip Raise': REPS, 'Glute Bridge March': REPS,
    'Double-Leg Abdominal Press': REPS, 'Dumbbell Goblet 2 Sec Hold Squat': LOAD, 'Dumbbell Kneeling Hold to Stand Clean Grip': LOAD, 'Weighted Stretch Lunge': LOAD,
    'Hand Plank': TIME, 'RKC Plank': TIME, 'Wall Sit': TIME, 'Copenhagen Plank': TIME, 'Suspension High Plank': TIME, 'Shadow Boxing': TIME, 'Bear Crawl': TIME,
    'Alternate Arm Leg Plank': TIME, 'Power Point Plank': TIME, 'Goblet Squat Prying Hold': LOAD_TIME, 'Weighted push-ups': LOAD, 'Hiking': 'distance_duration',
    'Jumping Jack': TIME, 'Jack Jump': TIME,
}


def row(source, it, name_en, name_pl, slug):
    low = name_en.lower()
    facts = it['facts']
    equipment = next((s for s, p in FROM_NAME if re.search(p, low)), None) or next((s for s, p in EQUIPMENT if re.search(p, it['equipment'])), 'other' if 'weighted' in low else 'body only')
    if equipment == 'body only' and 'weighted' in low:
        equipment = 'other'
    category = facts.get('category') or ('cardio' if CARDIO.search(low) else 'stretching' if STRETCH.search(low) or set(facts.get('patterns', ())) & {'stretch', 'mobility'} else 'plyometrics' if PLYO.search(low) else 'strength')
    if category == 'cardio' and not CARDIO.search(low):
        category = 'plyometrics' if source == 'plat' else category
    loaded = 'weighted' in low and 'non-weighted' not in low or equipment not in ('body only', 'exercise ball', 'foam roll') and not (equipment == 'other' and 'plate' not in low)
    if name_en in TRACKING:
        tracking = TRACKING[name_en]
    elif facts.get('tracking') and not (category == 'stretching' and 'stretch' in low):
        tracking = facts['tracking']
    elif DISTANCE.search(low) and category == 'cardio':
        tracking = 'distance_duration'
    elif HOLD.search(low) or category == 'stretching' and equipment in ('body only', 'exercise ball', 'foam roll', 'other') or (category == 'cardio' and equipment == 'machine'):
        tracking = 'weighted_duration' if loaded and category == 'strength' and equipment not in ('machine', 'bands') else 'duration'
    elif re.search(r'assisted|muscle-?up|push-?up|sit-?up|jump rope', low) and equipment in ('body only', 'machine', 'bands', 'other', 'medicine ball', 'exercise ball') and 'weighted' not in low:
        tracking = 'bodyweight_reps'
    else:
        tracking = 'weight_reps' if loaded else 'bodyweight_reps'
    strength = category in ('strength', 'plyometrics', 'olympic weightlifting', 'powerlifting', 'strongman')
    mechanic = facts.get('mechanic') if 'mechanic' in facts else 'isolation' if ISOLATION.search(low) and not re.search('press|squat|row|clean', low) else 'compound' if COMPOUND.search(low) else None
    force = facts.get('force') if 'force' in facts else 'static' if tracking.endswith('duration') and category != 'cardio' else 'pull' if PULL.search(low) and not re.search('push-?up|leg extension', low) else 'push' if PUSH.search(low) else None
    primary = it['primary'] or it['secondary'][:1] or [MAIN_MUSCLE[name_en]]
    return dict(
        catalogSlug=slug, nameEn=name_en, namePl=name_pl, nameSearch=name_en.lower(), aliases=[], category=category, force=force if force in ('pull', 'push', 'static') else None,
        mechanic=mechanic if strength and mechanic in ('compound', 'isolation') else None, level=facts.get('level') if facts.get('level') in ('beginner', 'intermediate', 'expert') else 'beginner' if category == 'stretching' else None,
        equipmentSlug=equipment, bodyPart=BODY_PARTS.get(primary[0]) if primary else None, trackingType=tracking, instructions=it['steps'], images=[], primaryMuscles=primary,
        secondaryMuscles=[m for m in it['secondary'] if m not in primary],
    )


def main(base_path, root):
    base = json.loads(pathlib.Path(base_path).read_text())['exercises']
    polish = json.loads((root / 'exercise-database-movekit-dev/data/i18n/pl.json').read_text())['exercises']
    names = {}
    for line in (HERE / 'names.tsv').read_text().splitlines():
        source, original, *rest = line.split('\t')
        names[source, original] = rest

    rows = list(base)
    seen = {key(r['nameEn'], BASE_GEAR.get(r['equipmentSlug'], r['equipmentSlug'])): r for r in rows}
    by_name = {r['nameEn'].lower(): r for r in rows}
    by_polish = {r['namePl'].lower(): r for r in rows}
    by_origin, slugs, notes, later, stats = {}, {r['catalogSlug'] for r in rows}, {}, [], collections.Counter()

    def absorb(target, it):
        """A duplicate still helps: its name becomes searchable and its text fills a gap."""
        fold = lambda s: re.sub('[^a-z0-9]+', ' ', s.lower()).strip()
        known = {fold(x) for x in [target['nameEn'], *target['aliases']]}
        for alias in [english(it['name']), *it['aliases']]:
            if fold(alias) not in known and len(target['aliases']) < 6:
                target['aliases'].append(alias)
                known.add(fold(alias))
        if not target['instructions']:
            target['instructions'] = it['steps']

    def describe(target, source, it):
        text = polish.get(it['facts']['slug'], {}).get('description') if source == 'mk' else None
        if text:
            notes.setdefault(target['catalogSlug'], no_dash(text))

    for source, it in sources(root):
        keys = [key(n, it['gear']) for n in [it['name'], *it['aliases']]]
        rest = names.get((source, it['name']))
        found = next((seen[k] for k in keys if k in seen), None)
        if isinstance(found, dict):
            absorb(found, it)
            describe(found, source, it)
            stats[source, 'same'] += 1
            continue
        verdict = found or (rest[0] if rest else '')
        if verdict == '-' or verdict.startswith('='):
            for k in keys:
                seen.setdefault(k, verdict)
            if verdict == '-':
                stats[source, 'left out'] += 1
            else:
                later.append((source, it, verdict[1:]))
            continue
        if not rest and source != 'mk':
            sys.exit(f'names.tsv has no Polish name for {source}: {it["name"]}')
        pl = rest[0] if rest else polish[it['facts']['slug']]['name']
        en = rest[1] if rest and len(rest) > 1 else english(it['name'])
        # Two rows a person cannot tell apart in the list are one exercise.
        twin = by_name.get(en.lower()) or by_polish.get(pl.lower())
        if twin:
            absorb(twin, it)
            describe(twin, source, it)
            by_origin[source + ':' + it['name']] = twin
            for k in keys:
                seen.setdefault(k, twin)
            stats[source, 'same'] += 1
            continue
        slug = re.sub('[^a-z0-9]+', '-', en.lower().replace('°', '')).strip('-')
        while slug in slugs:
            slug += '-2'
        slugs.add(slug)
        r = row(source, it, en, pl, slug)
        rows.append(r)
        by_name.setdefault(en.lower(), r)
        by_polish.setdefault(pl.lower(), r)
        by_origin[source + ':' + it['name']] = r
        if source == 'mk':
            r['aliases'] = [a for a in it['aliases'] if a.lower() != en.lower()][:5]
        describe(r, source, it)
        for k in keys:
            seen.setdefault(k, r)
        stats[source, 'new'] += 1

    chain = {f'{source}:{it["name"]}': wanted for source, it, wanted in later}
    for source, it, wanted in later:
        for _ in range(5):
            wanted = chain.get(wanted, wanted)
        target = by_origin.get(wanted) or by_name.get(wanted)
        if target is None:
            print('NO TARGET', it['name'], '=>', wanted)
            continue
        absorb(target, it)
        stats[source, 'same by hand'] += 1

    (ASSETS / 'exercises.catalog.json').write_text(json.dumps({'catalogVersion': VERSION, 'exercises': rows}, ensure_ascii=False, separators=(',', ':')))
    (ASSETS / 'exercises.notes.pl.json').write_text(json.dumps(notes, ensure_ascii=False, separators=(',', ':')))
    print(len(rows), 'exercises,', len(notes), 'Polish notes', dict(stats))
    print('unknown muscles', dict(UNKNOWN))


if __name__ == '__main__':
    main(sys.argv[1], pathlib.Path(sys.argv[2]))
