export function staffOptions(members) {
  const names = members.map(({ name }) => name.trim().replace(/\s+/gu, ' '));
  const keys = names.map((name) => name.normalize().toLocaleLowerCase('tr-TR'));
  const counts = new Map();
  for (const key of keys) counts.set(key, (counts.get(key) ?? 0) + 1);

  return members.map(({ id, accountNumber }, index) => ({
    value: id,
    label: counts.get(keys[index]) > 1 && accountNumber
      ? `${names[index]} · No ${accountNumber}`
      : names[index],
  }));
}
