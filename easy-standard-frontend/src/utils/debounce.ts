import { debounce, type DebouncedFunc } from 'lodash';

export function createDebounce<T extends (...args: never[]) => void>(
  callback: T,
  wait = 300
): DebouncedFunc<T> {
  return debounce(callback, wait);
}
