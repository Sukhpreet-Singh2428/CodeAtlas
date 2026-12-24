const validator = require("./validator");

export async function loadDynamicParser(loaderName: string) {
  validator.validatePayload(loaderName);
  return import(loaderName);
}
