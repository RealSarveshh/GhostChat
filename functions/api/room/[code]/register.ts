import { proxyRoom, PagesEnv } from "../../../../_lib/proxy";

export const onRequestPost = ({ request, env }: { request: Request; env: PagesEnv }) =>
  proxyRoom(request, env);
