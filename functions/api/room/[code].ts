import { proxyRoom, PagesEnv } from "../../../_lib/proxy";

export const onRequestGet = ({ request, env }: { request: Request; env: PagesEnv }) =>
  proxyRoom(request, env);

export const onRequestDelete = ({ request, env }: { request: Request; env: PagesEnv }) =>
  proxyRoom(request, env);
