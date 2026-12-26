import "@testing-library/jest-dom/vitest";
import { cleanup } from "@testing-library/react";
import { afterEach } from "vitest";

afterEach(cleanup);

// A test can end while a page is still about to ask for something. By then the test's fake BFF is
// gone, so the request would reach the network and fail the run. Outside a fake, nothing is sent
// and no answer comes: a test that forgot its fake sees the page stay at "Loading…".
globalThis.fetch = () => new Promise<Response>(() => undefined);
