import { cloneDeep } from 'lodash';

export function deepClone<T>(value: T): T {
  return cloneDeep(value);
}
