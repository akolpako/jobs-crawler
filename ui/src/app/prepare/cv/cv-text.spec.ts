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
  ])('splits %j', (text, first, rest) => {
    expect(firstSentence(text)).toEqual([first, rest]);
  });
});
