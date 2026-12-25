// A working copy of the app's workout screen, filled with a sample workout. Nothing is stored.
// Suggestions follow domain/Progression.kt and the tally marks follow ui/components/Tally.kt.
(function () {
  const phone = document.getElementById('console');
  if (!phone) return;

  const polish = document.documentElement.lang === 'pl';
  const tr = (en, pl) => (polish ? pl : en);
  const number = (value) => String(Math.round(value * 100) / 100).replace('.', polish ? ',' : '.');
  const grouped = (value) => String(Math.round(value)).replace(/\B(?=(\d{3})+$)/g, polish ? '\u00a0' : ',');
  const clock = (seconds) => Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2, '0');
  const load = (set) => number(set.kg) + ' kg × ' + set.reps;
  const volume = (sets) => sets.reduce((sum, set) => sum + set.kg * set.reps, 0);

  const STEP_KG = 2.5;
  const LOGGED_AT_START = 2;
  const last = (...pairs) => pairs.map(([kg, reps]) => ({ kg, reps }));
  const plan = [
    { name: tr('Barbell Bench Press', 'Wyciskanie sztangi na ławce płaskiej'), min: 6, max: 8, rest: 150, last: last([92.5, 9], [92.5, 9], [92.5, 8], [92.5, 8]) },
    { name: tr('Incline Dumbbell Press', 'Wyciskanie hantli na ławce skośnej'), min: 8, max: 12, rest: 120, last: last([60, 11], [60, 10], [60, 10]) },
    { name: tr('Cable Shoulder Press', 'Wyciskanie na barki na wyciągu'), min: 10, max: 12, rest: 90, last: last([55, 9], [55, 9], [55, 8]) },
    { name: tr('Triceps Pushdown', 'Prostowanie ramion na wyciągu'), min: 10, max: 12, rest: 90, last: last([42.5, 13], [42.5, 12], [42.5, 12]) },
  ];

  phone.innerHTML = `
    <div class="wo-top">
      <p class="wo-title">Push</p><p class="wo-volume fig" data-volume></p>
      <p class="wo-tally"><span data-tally></span><span class="fig" data-count></span></p>
    </div>
    <div class="wo-exercise">
      <p class="wo-name" data-name></p>
      <p class="wo-quiet" data-target></p>
      <p class="wo-advice" data-advice><span></span><button type="button" data-do="use">${tr('Use', 'Użyj')}</button></p>
      <ol class="wo-sets fig" data-sets></ol>
    </div>
    <div class="wo-console">
      <div class="wo-rest"><i data-bar></i>
        <p class="wo-clock fig" role="timer" data-clock></p>
        <button type="button" data-do="start">${tr('Start rest', 'Zacznij przerwę')}</button>
        <button type="button" data-do="less">−15 s</button><button type="button" data-do="more">+15 s</button>
        <button type="button" data-do="skip">${tr('Skip', 'Pomiń')}</button>
      </div>
      <p class="wo-now"><b data-now></b><span class="fig" data-before></span></p>
      <div class="wo-dials">
        <div role="group" aria-label="${tr('Weight', 'Ciężar')}">
          <p><output class="fig" data-kg></output> kg</p>
          <button type="button" data-do="kg-" aria-label="${tr('2.5 kg less', '2,5 kg mniej')}">−${number(STEP_KG)}</button><button type="button" data-do="kg+" aria-label="${tr('2.5 kg more', '2,5 kg więcej')}">+${number(STEP_KG)}</button>
        </div>
        <div role="group" aria-label="${tr('Repetitions', 'Powtórzenia')}">
          <p><output class="fig" data-reps></output> ${tr('reps', 'powt.')}</p>
          <button type="button" data-do="reps-" aria-label="${tr('One rep less', 'Jedno powtórzenie mniej')}">−1</button><button type="button" data-do="reps+" aria-label="${tr('One rep more', 'Jedno powtórzenie więcej')}">+1</button>
        </div>
      </div>
      <button type="button" class="wo-log" data-do="log"></button>
    </div>
    <p class="sr-only" role="status" data-status></p>`;

  const part = (name) => phone.querySelector(`[data-${name}]`);
  const button = (name) => phone.querySelector(`[data-do="${name}"]`);

  let workout, restEnds, restTotal, ticker;

  const all = () => workout.flatMap((exercise) => exercise.sets);
  const logged = () => all().filter((set) => set.done);
  const current = () => workout.find((exercise) => exercise.sets.some((set) => !set.done));

  // Double progression: fill the rep range first, then add weight and start the range again.
  function suggest({ min, max, last }) {
    const fewest = Math.min(...last.map((set) => set.reps));
    const kg = last[last.length - 1].kg;
    if (fewest >= max) return { kg: kg + STEP_KG, reps: min, text: tr('Go up to ', 'Wejdź na ') };
    if (fewest < min) return { kg, reps: min, text: tr('Stay at ', 'Zostań przy ') };
    return { kg, reps: fewest + 1, text: tr('One more rep: ', 'Jedno powtórzenie więcej: ') };
  }

  function delta(now, before) {
    const signed = (value, text) => (value > 0 ? '+' : '−') + text;
    const kg = now.kg - before.kg;
    const reps = now.reps - before.reps;
    const count = Math.abs(reps);
    return [
      kg && signed(kg, number(Math.abs(kg)) + ' kg'),
      reps && signed(reps, count + tr(count === 1 ? ' rep' : ' reps', ' powt.')),
    ].filter(Boolean).join(', ');
  }

  function tally(done, total, height = 20) {
    const step = height * 0.42, group = step * 4 + height * 0.35, inset = height * 0.1;
    let marks = '';
    for (let i = 0; i < total; i++) {
      const left = group * Math.floor(i / 5) + step / 2;
      const x = left + step * (i % 5);
      const line = i % 5 === 4
        ? [left - step * 0.4, height - inset * 2.5, left + step * 3.4, inset * 2.5]
        : [x, inset, x, height - inset];
      marks += `<line x1="${line[0]}" y1="${line[1]}" x2="${line[2]}" y2="${line[3]}"${i < done ? ' class="done"' : ''}/>`;
    }
    const width = group * Math.floor(total / 5) + step * (total % 5);
    return `<svg viewBox="0 0 ${width} ${height}" width="${width}" height="${height}" role="img" aria-label="${tr(`${done} of ${total} sets done`, `Zrobione serie: ${done} z ${total}`)}">${marks}</svg>`;
  }

  function paintRest() {
    const left = restEnds ? Math.max(0, Math.ceil((restEnds - Date.now()) / 1000)) : 0;
    if (restEnds && !left) return stopRest();
    const exercise = current();
    part('clock').textContent = clock(left || (exercise ? exercise.rest : 0));
    part('bar').style.transform = `scaleX(${left ? Math.min(1, left / restTotal) : 0})`;
    phone.classList.toggle('resting', left > 0);
    button('start').hidden = left > 0 || !exercise;
    ['less', 'more', 'skip'].forEach((name) => { button(name).hidden = !left; });
  }

  function startRest(seconds) {
    restTotal = seconds;
    restEnds = Date.now() + seconds * 1000;
    clearInterval(ticker);
    ticker = setInterval(paintRest, 250);
    paintRest();
  }

  // The rest buttons disappear with the rest, so the focus moves on to the button that logs the set.
  function stopRest() {
    const focused = phone.querySelector('.wo-rest').contains(document.activeElement);
    clearInterval(ticker);
    restEnds = 0;
    paintRest();
    if (focused) button('log').focus();
  }

  function paint() {
    const exercise = current();
    const sets = all();
    const done = logged();
    part('volume').textContent = grouped(volume(done)) + ' kg';
    part('tally').innerHTML = tally(done.length, sets.length);
    part('count').textContent = `${done.length}/${sets.length}`;
    phone.classList.toggle('finished', !exercise);

    if (!exercise) {
      part('name').textContent = tr('Every set is logged', 'Wszystkie serie zapisane');
      part('target').textContent = `${grouped(volume(done))} kg, ${tr('last time', 'ostatnio')} ${grouped(volume(plan.flatMap((item) => item.last)))} kg`;
      part('sets').innerHTML = workout.map(({ name, sets }) => `<li class="total"><span>${name}</span>${tally(sets.length, sets.length, 16)}</li>`).join('');
      part('now').textContent = part('before').textContent = '';
      button('log').textContent = tr('Start again', 'Zacznij od nowa');
      return;
    }

    const index = exercise.sets.findIndex((set) => !set.done);
    const set = exercise.sets[index];
    const before = exercise.last[index];
    const advice = suggest(exercise);
    part('name').textContent = exercise.name;
    part('target').textContent = tr('Target ', 'Cel ') + `${exercise.sets.length} × ${exercise.min}-${exercise.max}, ` + tr('rest ', 'przerwa ') + clock(exercise.rest);
    part('advice').firstElementChild.textContent = advice.text + load(advice);
    button('use').hidden = exercise.sets.every((item) => item.done || (item.kg === advice.kg && item.reps === advice.reps));

    part('sets').innerHTML = exercise.sets.map((item, i) => {
      const earlier = exercise.last[i];
      const note = item.done
        ? delta(item, earlier) || tr('same as last', 'jak ostatnio')
        : tr('last ', 'ostatnio ') + number(earlier.kg) + ' × ' + earlier.reps;
      const check = item.done ? `<svg viewBox="0 0 20 20" width="18" height="18" role="img" aria-label="${tr('Done', 'Zrobione')}"><path d="M4 10.5l4 4 8-9"/></svg>` : '';
      return `<li class="${item.done ? 'done' : i === index ? 'now' : ''}"><b>${load(item)}</b><span>${note}</span>${check}</li>`;
    }).join('');

    part('now').textContent = tr(`Set ${index + 1} of ${exercise.sets.length}`, `Seria ${index + 1} z ${exercise.sets.length}`);
    part('before').textContent = delta(set, before) || tr('same as last', 'jak ostatnio');
    part('kg').textContent = number(set.kg);
    part('reps').textContent = set.reps;
    button('log').textContent = tr('Log set', 'Zapisz serię');
  }

  function start() {
    workout = plan.map((exercise) => ({ ...exercise, sets: exercise.last.map((set) => ({ ...set, done: false })) }));
    all().slice(0, LOGGED_AT_START).forEach((set) => { set.done = true; });
    part('status').textContent = '';
    stopRest();
    paint();
  }

  function logSet() {
    const exercise = current();
    if (!exercise) return start();
    const index = exercise.sets.findIndex((set) => !set.done);
    const set = exercise.sets[index];
    set.done = true;
    paint();
    part('status').textContent = tr(
      `Set ${index + 1} logged: ${load(set)}. ${logged().length} of ${all().length} sets done.`,
      `Seria ${index + 1} zapisana: ${load(set)}. Zrobione serie: ${logged().length} z ${all().length}.`,
    );
    if (current()) startRest(exercise.rest);
    else stopRest();
  }

  function change(key, by, lowest) {
    const exercise = current();
    const set = exercise.sets.find((item) => !item.done);
    set[key] = Math.max(lowest, set[key] + by);
    paint();
  }

  function useSuggestion() {
    const exercise = current();
    const { kg, reps } = suggest(exercise);
    exercise.sets.filter((set) => !set.done).forEach((set) => Object.assign(set, { kg, reps }));
    paint();
    button('log').focus();
  }

  const actions = {
    'log': logSet,
    'use': useSuggestion,
    'kg-': () => change('kg', -STEP_KG, 0),
    'kg+': () => change('kg', STEP_KG, 0),
    'reps-': () => change('reps', -1, 1),
    'reps+': () => change('reps', 1, 1),
    'start': () => { startRest(current().rest); button('skip').focus(); },
    'less': () => { restEnds -= 15000; paintRest(); },
    'more': () => { restEnds += 15000; restTotal = Math.max(restTotal, Math.ceil((restEnds - Date.now()) / 1000)); paintRest(); },
    'skip': stopRest,
  };
  phone.addEventListener('click', (event) => {
    const target = event.target.closest('[data-do]');
    if (target) actions[target.dataset.do]();
  });

  start();
  phone.classList.add('live');
  const caption = phone.parentElement.querySelector('[data-live]');
  if (caption) caption.textContent = caption.dataset.live;
})();
