import { Catalog } from './en';
import { plural } from './plural';

const n = (count: number, one: string, few: string, many: string) =>
  `${count} ${plural('ru', count, { one, few, many, other: few })}`;
const word = (count: number, one: string, few: string, many: string) =>
  plural('ru', count, { one, few, many, other: few });

export const ru: Catalog = {
  problem: {
    unknown: 'Что-то пошло не так.',
    unreachable: 'Сервер недоступен.',
    serverFailed: 'Сбой на сервере; причина в его журнале.',
    answered: (status) => `Сервер ответил ${status}.`,
  },
  common: {
    loading: 'Загрузка…',
    retry: 'Повторить',
  },
  screens: {
    digest: 'Сводка',
    collect: 'Сбор',
    evaluate: 'Оценка',
    review: 'Просмотр',
    prepare: 'Подготовка',
    applied: 'Отклики',
    companies: 'Компании',
    settings: 'Настройки',
  },
  titles: {
    app: 'jobs-crawler',
    runs: 'Запуски',
    raw: 'Собранные вакансии',
    duplicates: 'Дубли',
  },
  shell: {
    main: 'Главное меню',
    home: 'Jobs crawler, на главную',
    pipeline: 'Конвейер',
    collectNow: 'Собрать сейчас',
    waitForAgent: (count) => `${word(count, 'ждёт', 'ждут', 'ждут')} агента: ${count}`,
    agentIdle: 'Здесь работает агент, ничего не ждёт',
    waitForYou: (count) => `${word(count, 'ждёт', 'ждут', 'ждут')} вас: ${count}`,
    waiting: (total, parts) => `${word(total, 'ждёт', 'ждут', 'ждут')} вас: ${total} (${parts})`,
    places: (count) => n(count, 'место', 'места', 'мест'),
    proposals: (count) => n(count, 'предложение', 'предложения', 'предложений'),
  },
  pipeline: {
    stages: {
      collect: 'Сбор',
      evaluate: 'Оценка',
      review: 'Просмотр',
      prepare: 'Подготовка',
      applied: 'Отклики',
    },
    waitingForText: (count) => word(count, 'ждёт текста', 'ждут текста', 'ждут текста'),
    lastRun: (at) => `последний запуск ${at}`,
    droppedByTitle: (count) => `${count} отсеяно по названию`,
    byBlockedCompany: (count) => `${count} из-за заблокированной компании`,
    merged: (count) => `${count} слито с прежним объявлением`,
    waitingForAgent: (count) => word(count, 'ждёт агента', 'ждут агента', 'ждут агента'),
    withAgent: () => 'у агента сейчас',
    filteredOut: (count) => `${count} отсеяно фильтром`,
    fresh: (_count, groups) => (groups ? `новые: ${groups}` : 'новые'),
    duplicates: () => 'возможные дубли',
    watched: () => 'в списке наблюдения',
    rejectedByYou: (count) => `${count} отклонено вами`,
    notStarted: () => 'не начаты',
    inWork: () => 'в работе',
    ready: () => 'готовы к отклику',
    closed: (count) => `${count} закрыто работодателем`,
    sent: () => 'отправлено',
    thisMonth: () => 'в этом месяце',
    sourceBlocked: (name) => `${name} заблокирован`,
    sourceEmpty: (name) => `${name} ничего не нашёл`,
    budgetSpent: (name) => `${name}: бюджет исчерпан`,
    sourceFailed: (name) => `${name}: сбой`,
    aSource: 'источник',
    runProblem: 'У последнего запуска была проблема',
    evaluationFailed: (error) => `Оценка не удалась: ${error}`,
    evaluationRunFailed: 'Последний запуск оценки не удался',
    alreadyRunning: 'Сбор уже идёт.',
  },
  unsaved: {
    title: (count) => `Отменить несохранённые изменения (${count})?`,
    text: 'Они пропадут, когда вы уйдёте со страницы.',
    confirm: 'Отменить',
  },
  settings: {
    title: 'Настройки',
    search: 'Поиск',
    data: 'Данные',
    general: 'Общие',
    parts: {
      proposals: 'Предложения',
      criteria: 'Критерии',
      sources: 'Источники',
      titleRules: 'Фильтр названий',
      schedule: 'Расписание',
      places: 'Места',
      export: 'Выгрузка и загрузка',
      language: 'Язык',
    },
    language: {
      lead: 'Язык интерфейса, сообщений сервера и текстов агента.',
      card: 'Основной язык',
      follow: 'Следуют языку:',
      followText:
        'интерфейс, сообщения сервера, новые переводы вакансий, новые справки о компаниях, тексты оценки агента.',
      stay: 'Остаются как есть:',
      stayText:
        'сохранённые переводы, справки и оценки, тексты вакансий и цитаты из них, ваши критерии и названия мест.',
      noSettings:
        'Выбирать пока нечего: настроек нет. Загрузите конфигурацию в разделе «Выгрузка и загрузка» или запустите сервер с пресетом.',
      loadFailed: 'Не удалось прочитать настройки',
      saved: 'Сохранено.',
      conflict: (detail) =>
        `${detail} Страница показывает настройки в том виде, в каком они сохранены сейчас; выберите снова.`,
    },
  },
  shared: {
    vacancyText: {
      group: 'Язык текста',
      original: 'Оригинал',
      hint: 'Перевёл агент. Цитаты отмечены в оригинале.',
      empty: 'Текста пока нет. Его скачает следующий сбор.',
      minus: (label) => `(минус: ${label})`,
    },
  },
};
