import type { App, Component } from 'vue';

function toPascalCase(input: string): string {
  return input
    .split('-')
    .filter(Boolean)
    .map((segment) => segment.charAt(0).toUpperCase() + segment.slice(1))
    .join('');
}

export function registerGlobalComponents(app: App): void {
  const modules = import.meta.glob('../components/common/*.vue', { eager: true });

  Object.entries(modules).forEach(([path, moduleDefinition]) => {
    const component = (moduleDefinition as { default: Component }).default as Component & {
      name?: string;
    };
    const fileName = path.split('/').pop()?.replace('.vue', '') ?? '';
    const componentName = component.name ?? toPascalCase(fileName);

    if (componentName) {
      app.component(componentName, component);
    }
  });
}
