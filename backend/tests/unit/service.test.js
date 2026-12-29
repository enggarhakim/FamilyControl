import { MemoryStore } from '../support/memory-store.js';
import { serviceSuite } from '../support/service-suite.js';

serviceSuite('memory', () => new MemoryStore());
