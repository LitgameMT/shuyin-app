// 鼠音 (Shuyin) - 保活健康检查 Edge Function
// 作者: 白玖

Deno.serve(() => {
  return new Response(
    JSON.stringify({
      ok: true,
      app: "shuyin",
      timestamp: new Date().toISOString(),
    }),
    {
      status: 200,
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        "Access-Control-Allow-Origin": "*",
      },
    },
  );
});
