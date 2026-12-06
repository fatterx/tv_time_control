#!/usr/bin/env python3
# Copyright 2026 caden
# SPDX-License-Identifier: Apache-2.0
"""Build reproducible regional practice banks and validate the distributed TSVs."""

import argparse
import csv
import itertools
import random
import re
import string
from collections import Counter, defaultdict
from dataclasses import dataclass
from fractions import Fraction
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DATA = ROOT / 'tools/question-data'
OUTPUT = ROOT / 'app/src/main/assets/questions'
LANGUAGES = 'en zh-Hant ja ko th id hi ms pt es'.split()
SUBJECTS = ('MATH', 'ENGLISH', 'LANGUAGE_ARTS')
TARGET = 200


def table(name):
    with (DATA / f'{name}.tsv').open(encoding='utf-8') as source:
        return [row for row in csv.reader(source, delimiter='|', quoting=csv.QUOTE_NONE)
                if row and not row[0].startswith('#')]


@dataclass(frozen=True)
class Profile:
    region: str
    language: str
    money: str
    scale: int
    grouping: str
    sixth_grade: str
    names: tuple

    @property
    def decimal_mark(self):
        return ',' if self.language == 'pt' or self.region == 'es-ES' else '.'


def profiles():
    for region, language, money, scale, grouping, sixth_grade, names in table('profiles'):
        yield Profile(region, language, money, int(scale), grouping, sixth_grade, tuple(names.split(',')))


def localized_table(name, language):
    column = LANGUAGES.index(language) + 1
    return {row[0]: row[column] for row in table(name)}


def regional_text(profile):
    replacements = {old: new for region, old, new in table('region-words') if region == profile.region}
    if not replacements:
        return str
    terms = '|'.join(map(re.escape, sorted(replacements, key=len, reverse=True)))
    if profile.language != 'zh-Hant':
        terms = r'(?<!\w)(?:' + terms + r')(?!\w)'
    pattern = re.compile(terms)
    return lambda value: pattern.sub(lambda match: replacements[match[0]], str(value))


class Bank:
    def __init__(self, profile, grade, subject):
        self.profile = profile
        self.grade = grade
        self.subject = subject
        self.random = random.Random(f'{profile.region}/{grade}/{subject}')
        self.prompts = localized_table('prompts', profile.language)
        self.region = regional_text(profile)
        self.topics = defaultdict(dict)

    def text(self, key, **values):
        return self.prompts[key].format(**values)

    def add(self, topic, prompt, correct, wrong):
        prompt = self.region(prompt)
        correct = self.region(correct)
        alternatives = list(dict.fromkeys(self.region(option) for option in wrong))
        alternatives = [option for option in alternatives if option and option != correct]
        if len(alternatives) < 3:
            raise ValueError((self.profile.region, topic, prompt, correct, alternatives))
        self.topics[topic][prompt] = (correct, *self.random.sample(alternatives, 3))

    def numeric(self, topic, prompt, answer, common_errors=(), step=1):
        errors = set(common_errors)
        errors.update(answer + step * delta for delta in (-4, -3, -2, -1, 1, 2, 3, 4))
        self.add(topic, prompt, answer, sorted(error for error in errors if error >= 0 and error != answer))

    def rows(self):
        topic_lists = []
        for questions in self.topics.values():
            rows = list(questions.items())
            self.random.shuffle(rows)
            topic_lists.append(rows)
        prompts = set()
        for items in itertools.zip_longest(*topic_lists):
            for item in items:
                if item is None:
                    continue
                prompt, options = item
                if prompt in prompts:
                    continue
                prompts.add(prompt)
                yield (self.subject, str(self.grade), prompt, *options)
                if len(prompts) == TARGET:
                    return
        raise ValueError(f'{self.profile.region} {self.subject} {self.grade}: only {len(prompts)} questions')


def mathematics(bank):
    grade = bank.grade
    region = bank.profile
    rng = bank.random
    scale = region.scale
    for index in range(240):
        if grade == 1:
            left = rng.randrange(1, 19)
            right = rng.randrange(1, 21 - left)
            total = left + right
            bank.numeric('add', f'{left} + {right} = ?', total)
            bank.numeric('subtract', f'{total} − {right} = ?', left)
            bank.numeric('story_add', bank.text('pencils_add', a=left, b=right), total)
            bank.numeric('story_sub', bank.text('pencils_sub', a=total, b=right), left)
            bank.numeric('between', bank.text('between', a=left, b=left + 2), left + 1)
            a, b = rng.sample(range(1, 21), 2)
            bank.numeric('compare', bank.text('larger', a=a, b=b), max(a, b), [min(a, b)])
            bank.numeric('missing', bank.text('missing', a=left, b=total), right)
            continue

        ceiling = (100, 1000, 10000, 100000, 1000000)[grade - 2]
        left = rng.randrange(5, ceiling * 3 // 5)
        right = rng.randrange(3, ceiling - left)
        total = left + right
        bank.numeric('add', f'{left} + {right} = ?', total, [abs(left - right)])
        bank.numeric('subtract', f'{total} − {right} = ?', left, [right, total + right])
        bank.numeric('missing', bank.text('missing', a=left, b=total), right, [left, total])
        numbers = rng.sample(range(ceiling // 10, ceiling), 4)
        bank.add('compare', bank.text('least', words=' / '.join(map(str, numbers))),
                 min(numbers), [n for n in numbers if n != min(numbers)])
        if grade <= 3:
            price = rng.randrange(2, 30 if grade == 2 else 60) * scale
            payment = price + scale * rng.randrange(2, 30)
            bank.numeric('change', bank.text('change', a=price, b=payment, money=region.money),
                         payment - price, [price, payment], step=scale)
            start = rng.randrange(7 * 12, 16 * 12) * 5
            minutes = rng.choice((10, 15, 20, 25, 30, 35, 45, 50))
            hour_text = lambda value: f'{value // 60}:{value % 60:02}'
            bank.numeric('time', bank.text('time', a=hour_text(start), b=hour_text(start + minutes)),
                         minutes, step=5)

        if grade == 2 and region.grouping == 'no':
            continue
        if grade == 2:
            tables = range(2, 10) if region.grouping == 'full' else tuple(map(int, region.grouping.split(',')))
            a = rng.choice(tables)
            b = rng.randrange(2, 11)
        else:
            a = rng.randrange(2, 11 if grade == 3 else 26)
            b = rng.randrange(2, 13 if grade == 3 else 31)
        bank.numeric('groups', bank.text('groups', a=a, b=b), a * b, [a + b])
        bank.numeric('share', bank.text('share', a=a * b, b=a), b, [a, a * b])
        if grade <= 3:
            bank.numeric('cost', bank.text('cost', a=a * scale, b=b, money=region.money),
                         a * b * scale, [(a + b) * scale], step=scale)
        if grade == 3:
            metres = rng.randrange(1, 45)
            bank.numeric('measurement', bank.text('measurement', a=metres), metres * 100, [metres * 10, metres * 1000], 100)
            continue
        if grade < 4:
            continue

        a, b = rng.sample(range(3, 12 + 4 * (grade - 3)), 2)
        bank.numeric('area', bank.text('area', a=a, b=b), a * b, [2 * (a + b), a + b])
        bank.numeric('perimeter', bank.text('perimeter', a=a, b=b), 2 * (a + b), [a + b, a * b])
        den = rng.randrange(3, 10 if grade == 4 else 19)
        numerator = rng.randrange(1, den)
        multiple = rng.randrange(2, 20)
        bank.numeric('fraction_of', bank.text('fraction_of', a=numerator, b=den, c=den * multiple),
                     numerator * multiple, [den * multiple, multiple])
        addend = rng.randrange(1, den)
        result = Fraction(numerator + addend, den)
        bank.add('fraction_add', bank.text('fraction_add', a=numerator, b=addend, c=den), str(result),
                 [str(Fraction(numerator + addend + delta, den)) for delta in (-2, -1, 1, 2, 3)
                  if numerator + addend + delta > 0])
        if grade >= 5:
            x, y = rng.sample(range(15, 500), 2)

            def decimal(value):
                return f'{value // 100}{region.decimal_mark}{value % 100:02}'

            bank.add('decimal', bank.text('decimal_sum', a=decimal(x), b=decimal(y)), decimal(x + y),
                     [decimal(x + y + delta) for delta in (-10, -1, 1, 10, 100)])
            c = rng.randrange(2, 13)
            bank.numeric('volume', bank.text('volume', a=a, b=b, c=c), a * b * c, [a * b, a + b + c])
        if grade == 6:
            percent = rng.choice((5, 10, 15, 20, 25, 40, 50, 60, 75))
            price = rng.randrange(2, 26) * 20 * scale
            saving = price * percent // 100
            bank.numeric('discount', bank.text('discount', a=percent, b=price, money=region.money),
                         saving, [price - saving, price], step=scale)
            if region.sixth_grade == 'ratio':
                x, y = rng.sample(range(2, 10), 2)
                factor = rng.randrange(2, 18)
                bank.numeric('ratio', bank.text('ratio', a=x, b=y, c=x * factor), y * factor, [x * factor, factor])
            else:
                d = rng.choice((2, 3, 4, 6, 8, 12))
                e = rng.choice([k for k in (2, 3, 4, 6, 8, 12) if k != d])
                n, m = rng.randrange(1, d), rng.randrange(1, e)
                result = Fraction(n, d) + Fraction(m, e)
                bank.add('unlike_fractions', f'{n}/{d} + {m}/{e} = ?', str(result),
                         [str(Fraction(n + m, d + e)), str(Fraction(n, d)), str(Fraction(m, e)),
                          str(result + Fraction(1, d * e)), str(result + Fraction(1, min(d, e)))])


def vocabulary(profile):
    index = LANGUAGES.index(profile.language) + 1
    region = regional_text(profile)
    groups = defaultdict(list)
    matchups = []
    for row in table('vocabulary'):
        group, english = row[:2]
        local = region(row[index])
        english = region(english) if profile.region == 'en-GB' else english
        groups[group].append(local)
        matchups.append((group, english, local))
    return groups, matchups


def language_arts(bank):
    rng = bank.random
    grade = bank.grade
    groups, _ = vocabulary(bank.profile)
    labels = localized_table('groups', bank.profile.language)
    selected = list(groups)[:min(8, 4 + grade)]
    group_words = [w for group in selected for w in groups[group]]
    separator = '、' if bank.profile.language in {'ja', 'zh-Hant'} else ', '
    for group in selected:
        members = groups[group]
        outside = [word for word in group_words if word not in members]
        other = [labels[key] for key in selected if key != group]
        for index, anchor in enumerate(members):
            topic = 'category' if grade <= 2 else 'summary'
            key = 'group_words' if grade <= 2 else 'read_topic'
            examples = (2 if grade == 1 else 3)
            bank.add('relations', bank.text('contains', word=anchor),
                     members[(index + 1) % len(members)], outside)
            for chosen in rng.sample(list(itertools.combinations([w for w in members if w != anchor], examples - 1)), 6):
                word_list = separator.join((anchor, *chosen))
                bank.add(topic, bank.text(key, words=word_list), labels[group], other)
    pairs = [pair.split('~') for pair in localized_table('opposites', bank.profile.language).values()]
    start = 0 if grade <= 3 else 10
    end = min(len(pairs), 8 + grade * 3)
    for first, second in pairs[start:end]:
        words = [option for pair in pairs[start:end] for option in pair if option not in (first, second)]
        bank.add('opposites', bank.text('opposite', word=first), second, words)
        # Several languages have the same adjective for slow and late.
        if sum(word == second for pair in pairs[start:end] for word in pair) == 1:
            bank.add('opposites', bank.text('opposite', word=second), first, words)

    events = [pair.split('~') for pair in localized_table('causes', bank.profile.language).values()]
    statements = [part for pair in events for part in pair]
    for first, second in events:
        if grade >= 3:
            wrong = [s for s in statements if s not in {first, second}]
            bank.add('cause', bank.text('cause', a=first, b=second), first, [second, *wrong])
            bank.add('effect', bank.text('effect', a=first, b=second), second, [first, *wrong])
        if grade >= 2:
            for latter in rng.sample([s for s in statements if s != first], 6):
                wrong = [s for s in statements if s not in {first, latter}]
                bank.add('order_first', bank.text('first_event', a=first, b=latter), first, [latter, *wrong])
                if grade >= 3:
                    bank.add('order_later', bank.text('second_event', a=first, b=latter), latter, [first, *wrong])
        if grade >= 3:
            wrong = [s for s in statements if s != second]
            for name in bank.profile.names:
                passage = f'{name}: “{second}”'
                bank.add('direct_quote', bank.text('quotation', passage=passage), second, wrong)
    local_reading(bank)


def local_reading(bank):
    # These exercises teach a writing convention particular to the region.
    for region, grade, word, reading, other1, other2, other3 in table('reading'):
        if region == bank.profile.region and int(grade) == bank.grade:
            bank.add('pronunciation', bank.text('pronunciation', word=word), reading, (other1, other2, other3))
    for region, grade, prompt, correct, *distractors in table('local-lessons'):
        if region in {bank.profile.region, bank.profile.language} and int(grade) == bank.grade:
            bank.add('local_writing', prompt, correct, distractors)
    if bank.grade >= 4:
        for scenario in localized_table('inference', bank.profile.language).values():
            passage, correct, *distractors = scenario.split('~')
            for name in bank.profile.names:
                prompt = bank.text('notice_purpose', passage=passage.format(name=name))
                bank.add('purpose', prompt, correct, distractors)


def english(bank):
    grade = bank.grade
    rng = bank.random
    profile = bank.profile
    groups, entries = vocabulary(profile)
    basic = {'animals', 'fruit', 'school', 'travel'}
    carry = {'glue', 'scissors', 'chalk', 'transport'}
    relevant = [(group, word, local) for group, word, local in entries if grade >= 2 or group in basic]
    words = [word for _, word, _ in relevant]
    local_words = [local for _, _, local in relevant]
    letters = string.ascii_uppercase
    if grade <= 2:
        for word in words:
            for key, letter in (('first_letter', word[0]), ('last_letter', word[-1])):
                capital = letter.upper()
                bank.add(key, bank.text(key, word=word), capital, [c for c in letters if c != capital])
        for index in range(len(letters) - 1):
            a, b = letters[index:index + 2]
            bank.add('alphabet_next', bank.text('next_letter', letter=a), b, [c for c in letters if c != b])
            bank.add('alphabet_previous', bank.text('prev_letter', letter=b), a, [c for c in letters if c != a])
    if profile.language != 'en':
        for _, word, local in relevant:
            bank.add('word_to_english', bank.text('translate', word=local), word, [w for w in words if w != word])
            bank.add('word_from_english', bank.text('meaning', word=word), local, [w for w in local_words if w != local])
    elif grade <= 2:
        labels = localized_table('groups', 'en')
        for group in groups:
            other_groups = [label for key, label in labels.items() if key != group]
            for chosen in rng.sample(list(itertools.combinations(groups[group], 3)), 12):
                bank.add('reading_vocab', bank.text('group_words', words=', '.join(chosen)), labels[group], other_groups)
    if grade >= 2:
        for word in words:
            if word in carry:
                continue
            if grade <= 3 and word not in {'herb', 'hour'}:
                article = 'an' if word[0] in 'aeiou' else 'a'
                bank.add('articles', bank.text('fill', sentence=f'I saw ___ {word}.'), article,
                         [option for option in ('a', 'an', 'many', 'those') if option != article])
                stem = word
                if stem.endswith('y') and stem[-2] not in 'aeiou':
                    plural = stem[:-1] + 'ies'
                elif stem.endswith(('s', 'sh', 'ch', 'x', 'z')):
                    plural = stem + 'es'
                else:
                    plural = stem + 's'
                # These nouns either have irregular plurals or already denote a plural object.
                if stem not in {'scissors', 'series', 'deer', 'sheep', 'saxophone', 'volcano', 'piano', 'zoo',
                                'ferry', 'subway', 'tram', 'photo', 'ocean', 'leaf', 'eraser',
                                'marsh', 'beach', 'bus', 'vest', 'glacier', 'waterfall', 'grass', 'trousers',
                                'giraffe', 'school supplies', 'underground', 'rubber'}:
                    bank.add('plurals', bank.text('plural', word=stem), plural,
                             [stem, stem + 'ies', stem + 'es', stem + 's', stem + 'ed'])
    if grade < 3:
        return

    for base, third, past, participle, progressive, obj in table('verbs'):
        forms = set((base, third, past, participle, progressive))
        wrong_forms = lambda answer: sorted(forms - {answer})
        for name in profile.names:
            if grade <= 4:
                bank.add('simple_past', bank.text('past', sentence=f'Yesterday, {name} ___ {obj}.'), past, wrong_forms(past))
                bank.add('simple_present', bank.text('present', sentence=f'Every week, {name} ___ {obj}.'), third,
                         wrong_forms(third))
            if grade == 4:
                bank.add('past_continuous', bank.text('fill', sentence=f'When I arrived, {name} was ___ {obj}.'),
                         progressive, wrong_forms(progressive))
            if grade == 5:
                bank.add('perfect', bank.text('perfect', sentence=f'{name} has already ___ {obj}.'),
                         participle, wrong_forms(participle))
                bank.add('future', bank.text('fill', sentence=f'Tomorrow, {name} will ___ {obj}.'),
                         base, wrong_forms(base))
                bank.add('present_continuous', bank.text('fill', sentence=f'Look! {name} is ___ {obj}.'),
                         progressive, wrong_forms(progressive))
            if grade == 6:
                bank.add('past_perfect', bank.text('fill', sentence=f'Before lunch, {name} had already ___ {obj}.'),
                         participle, wrong_forms(participle))
                if obj.startswith(('a ', 'an ')) and base not in {'see', 'forget', 'eat', 'wear', 'grow', 'hold'}:
                    blank = f'{obj[0].upper() + obj[1:]} was ___ by {name}.'
                    bank.add('passive', bank.text('passive', sentence=blank), participle, wrong_forms(participle))
                bank.add('modal', bank.text('fill', sentence=f'{name} should ___ {obj} before leaving.'),
                         base, wrong_forms(base))


GENERATORS = dict(zip(SUBJECTS, (mathematics, english, language_arts), strict=True))


def generate(profile):
    yield '# Subject\tGrade (1–6)\tPrompt\tCorrect answer\tWrong 1\tWrong 2\tWrong 3'
    for subject, generator in GENERATORS.items():
        for grade in range(1, 7):
            yield f'# {subject} · {grade}'
            bank = Bank(profile, grade, subject)
            generator(bank)
            for row in bank.rows():
                yield '\t'.join(row)


def validate(path):
    counts = Counter()
    seen = set()
    for no, line in enumerate(path.read_text(encoding='utf-8').splitlines(), 1):
        if not line or line.startswith('#'):
            continue
        fields = line.split('\t')
        assert len(fields) == 7 and all(text.strip() == text and text for text in fields), (path, no, fields)
        subject, grade, prompt, *choices = fields
        assert subject in SUBJECTS and grade in '123456' and len(grade) == 1, (path, no, fields)
        assert len(set(choices)) == 4, (path, no, fields)
        assert (subject, grade, prompt) not in seen, (path, no, fields)
        seen.add((subject, grade, prompt))
        counts[subject, grade] += 1
    expected = {(subject, str(grade)): TARGET for subject in SUBJECTS for grade in range(1, 7)}
    assert counts == expected, (path, counts)
    return sum(counts.values())


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='Verify files against the inputs without rewriting them')
    args = parser.parse_args()
    expected = {OUTPUT / 'zh-CN.tsv'}
    for profile in profiles():
        path = OUTPUT / f'{profile.region}.tsv'
        expected.add(path)
        content = '\n'.join(generate(profile)) + '\n'
        if args.check:
            assert path.read_text(encoding='utf-8') == content, f'{path} is out of date'
        else:
            path.write_text(content, encoding='utf-8')
    assert set(OUTPUT.glob('*.tsv')) == expected
    count = sum(validate(path) for path in sorted(expected))
    print(f'{len(expected)} regional banks · {count:,} questions · {TARGET} per subject and grade')


if __name__ == '__main__':
    main()
