export const logger = {
  debug: (...messages: unknown[]): void => {
    if (import.meta.env.DEV) {
      console.debug(...messages);
    }
  },
  info: (...messages: unknown[]): void => {
    if (import.meta.env.DEV) {
      console.info(...messages);
    }
  },
  warn: (...messages: unknown[]): void => {
    console.warn(...messages);
  },
  error: (...messages: unknown[]): void => {
    console.error(...messages);
  }
};

export function disableProductionConsoleLog(): void {
  console.log = () => undefined;
}
