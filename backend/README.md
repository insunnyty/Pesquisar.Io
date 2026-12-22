# MetaBuscador MVP

Backend de metabusca em Java 21+, sem frameworks e sem dependências externas. Integra Brave Search API e busca da Wikipédia em português; não rastreia a web nem mantém um índice próprio.

## Requisitos

- JDK 21 ou superior.
- Uma chave ativa da Brave Search API em `BRAVE_API_KEY` para habilitar resultados web. A chave nunca é embutida no código nem enviada ao navegador.

Sem a chave da Brave, o servidor inicia normalmente, registra um aviso sem dados da pesquisa e continua usando a Wikipédia.

## Compilar e executar (PowerShell)

Execute a partir da raiz do projeto:

```powershell
$env:BRAVE_API_KEY = "sua-chave-da-brave"
$sources = Get-ChildItem .\backend\src\main\java -Recurse -Filter *.java |
    ForEach-Object { $_.FullName }
New-Item -ItemType Directory -Force .\backend\out | Out-Null
javac --release 21 --add-modules jdk.httpserver -encoding UTF-8 -d .\backend\out $sources
java --add-modules jdk.httpserver -cp .\backend\out metasearch.Main
```

O servidor inicia em `http://localhost:8080/` e serve também a interface do projeto. Abra essa URL e pesquise; os resultados aparecem em uma página separada. Para testar somente a API:

```powershell
curl.exe --get "http://localhost:8080/search" --data-urlencode "q=Java"
```

Exemplo de resposta:

```json
{
  "query": "Java",
  "results": [
    {
      "title": "Java (linguagem de programação)",
      "url": "https://example.com/java",
      "snippet": "Descrição do resultado.",
      "source": "brave",
      "rank": 1,
      "score": 0.01639344262295082
    }
  ],
  "instantAnswer": null
}
```

O endpoint aceita `GET /search?q=...` e preflight `OPTIONS`. Consultas vazias ou maiores que 256 caracteres recebem HTTP 400. Se os dois provedores falharem, recebe HTTP 503; falhas individuais não impedem o outro provedor de responder.

## Privacidade e operação

- O serviço não registra IP do cliente, cookies, User-Agent do cliente ou consultas em logs.
- A consulta é mantida apenas no cache em memória por até 10 minutos, como chave normalizada, e é removida após expirar.
- Para responder, a consulta é enviada à Brave e à Wikipédia. Esses provedores recebem a consulta e podem processá-la de acordo com suas próprias políticas; o servidor envia a eles o IP de saída do servidor.
- O CORS está aberto (`*`) para facilitar o MVP e não usa credenciais. Em produção, restrinja as origens e adicione controle de uso/limites para proteger a chave da Brave.
- O servidor usa a porta 8080. Não exponha publicamente sem HTTPS, controle de tráfego e configuração de CORS apropriada.
