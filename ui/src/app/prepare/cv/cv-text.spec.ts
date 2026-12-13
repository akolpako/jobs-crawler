import { firstSentence } from './cv-text';

describe('firstSentence', () => {
  it.each([
    ['Name the role. It answers the main ask.', 'Name the role.', 'It answers the main ask.'],
    ['Have you run Terraform? Then name it.', 'Have you run Terraform?', 'Then name it.'],
    [
      'Name the result, e.g. faster builds. Keep it short.',
      'Name the result, e.g. faster builds.',
      'Keep it short.',
    ],
    ['Nennen Sie z.B. Kafka. Dann den Rest.', 'Nennen Sie z.B. Kafka.', 'Dann den Rest.'],
    ['Назовите, т.е. Kafka. Потом остальное.', 'Назовите, т.е. Kafka.', 'Потом остальное.'],
    ['Nennen Sie z. B. Kafka. Dann den Rest.', 'Nennen Sie z. B. Kafka.', 'Dann den Rest.'],
    ['Назовите, т. е. Kafka. Потом остальное.', 'Назовите, т. е. Kafka.', 'Потом остальное.'],
    ['Name it, i. e. Kafka. Then the rest.', 'Name it, i. e. Kafka.', 'Then the rest.'],
    ['  One sentence only.  ', 'One sentence only.', ''],
    ['No full stop at the end', 'No full stop at the end', ''],
    [
      'Show your work with Node.js. Then the rest.',
      'Show your work with Node.js.',
      'Then the rest.',
    ],
    [
      'Name the stack you use in it. Then the rest.',
      'Name the stack you use in it.',
      'Then the rest.',
    ],
  ])('splits %j', (text, first, rest) => {
    expect(firstSentence(text)).toEqual([first, rest]);
  });

  it.each([
    'bspw.',
    'bzw.',
    'ca.',
    'd.h.',
    'e.g.',
    'etc.',
    'evtl.',
    'exkl.',
    'ggf.',
    'i.d.R.',
    'i.e.',
    'inkl.',
    'sog.',
    'u.a.',
    'usw.',
    'vgl.',
    'z.B.',
    'z.Zt.',
    'zzgl.',
    'Ggf.',
    'approx.',
    'excl.',
    'incl.',
    'max.',
    'min.',
    'resp.',
    'vs.',
    'Dr.',
    'Nr.',
    'Prof.',
    'Sr.',
    'напр.',
  ])('does not end the sentence at %s', (abbreviation) => {
    const sentence = `Name your work ${abbreviation} Kafka in it.`;

    expect(firstSentence(`${sentence} Then the rest.`)).toEqual([sentence, 'Then the rest.']);
  });
});
