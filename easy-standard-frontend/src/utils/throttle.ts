import { throttle, type DebouncedFunc } from 'lodash';

export function createThrottle<T extends (...args: never[]) => void>(
  callback: T,
  wait = 300
): DebouncedFunc<T> {
  return throttle(callback, wait);
}
