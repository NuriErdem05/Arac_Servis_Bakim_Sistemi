export function accountLabel(name, accountNumber) {
  return accountNumber ? `${name} · ${accountNumber}` : name;
}
