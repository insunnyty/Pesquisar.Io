> **Resumo do projeto:** **Pesquisar.io** é um projeto de portfólio desenvolvido para demonstrar conhecimento das bases e da estrutura de um site, além do desenvolvimento de um backend bem estruturado com API. Ele apresenta um buscador limpo e moderno, sem utilização de framework no frontend ou no backend.

# Pesquisar.io

Pesquisar.io é uma aplicação web de pesquisa que combina resultados da Wikipédia em português com resultados da web fornecidos pela Brave Search API. A interface é feita em HTML, CSS e JavaScript, e o backend é um servidor Java leve, sem Maven, Gradle ou frameworks.

O projeto pode ser executado em Windows, macOS ou Linux. Esta documentação foi organizada principalmente para usuários do Windows.

## Funcionalidades

- Pesquisa por texto.
- Pesquisa por voz no navegador.
- Resposta em destaque da Wikipédia com infobox.
- Resultados da Brave Search quando uma chave da API está configurada.
- Acessos rápidos armazenados no navegador.
- Página de resultados separada.
- API HTTP simples em `GET /search?q=termo`.

## Limitações atuais

- O modo **Pesquisa por IA** existe na interface, mas ainda não possui um provedor de IA integrado.
- A câmera e o envio de imagens funcionam como anexos, mas a **busca reversa por imagem** ainda não está integrada.
- Sem `BRAVE_API_KEY`, a aplicação continua funcionando com resultados da Wikipédia.
- Os recursos de voz e câmera dependem do suporte e das permissões do navegador.

## Tecnologias

- Frontend: HTML5, CSS e JavaScript.
- Backend: Java 21 ou superior.
- Servidor HTTP: `com.sun.net.httpserver`, incluído no JDK.
- Dependências externas: nenhuma para compilar o projeto.
- Internet: necessária para pesquisar na Wikipédia e na Brave.

## Estrutura do projeto

```text
Pesquisar/
├── index.html                 # Página inicial
├── resultados.html            # Página de resultados
├── style.css                  # Estilos
├── script.js                  # Inicialização da página inicial
├── scripts/                   # Módulos JavaScript da interface
└── backend/
    ├── src/main/java/         # Código-fonte Java
    └── out/                   # Classes compiladas
```

## Requisitos

Instale os seguintes itens antes de iniciar:

1. **JDK 21 ou superior**
   - A aplicação usa recursos presentes no Java 21.
   - Instale um JDK, não apenas um JRE.
2. **Git**, opcional, caso queira baixar pelo terminal.
3. **Um navegador moderno**
   - Chrome, Edge ou Firefox são recomendados.
4. **Conexão com a internet**

Verifique a instalação do Java no PowerShell:

```powershell
java -version
javac -version
```

As duas linhas devem retornar uma versão do Java 21 ou superior.

No Windows, o JDK pode ser obtido em:

- https://adoptium.net/
- https://www.oracle.com/java/technologies/downloads/

## Baixar o projeto

### Opção 1: Usando Git

```powershell
git clone <URL_DO_REPOSITORIO>
cd Pesquisar
```

Substitua `<URL_DO_REPOSITORIO>` pelo endereço fornecido pelo responsável pelo projeto.

### Opção 2: Arquivo ZIP

1. Baixe o arquivo `.zip` do projeto.
2. Extraia a pasta em um local acessível, como `Documentos`.
3. Abra o PowerShell nessa pasta ou use `cd`:

```powershell
cd "C:\caminho\para\Pesquisar"
```

Confirme que `index.html` e a pasta `backend` estão na pasta atual.

## Compilar o backend no Windows

Abra o PowerShell na raiz do projeto, isto é, na pasta que contém `index.html` e `backend`.

Execute:

```powershell
$sources = Get-ChildItem .\backend\src\main\java -Recurse -Filter *.java |
    ForEach-Object { $_.FullName }

New-Item -ItemType Directory -Force .\backend\out | Out-Null

javac --release 21 --add-modules jdk.httpserver `
    -encoding UTF-8 `
    -d .\backend\out `
    $sources
```

Não deve aparecer nenhuma mensagem de erro. A compilação gera os arquivos `.class` dentro de `backend\out`.

Se o Java estiver instalado, mas o PowerShell não encontrar `javac`, confira se a pasta `bin` do JDK está configurada na variável `PATH` ou reinstale o JDK selecionando essa opção.

## Iniciar a aplicação

Na raiz do projeto, execute:

```powershell
java --add-modules jdk.httpserver `
    -cp .\backend\out `
    metasearch.Main
```

A saída esperada será parecida com:

```text
MetaBuscador iniciado em http://localhost:8080/
```

Abra no navegador:

- http://localhost:8080/

Para parar o servidor, volte ao PowerShell e pressione `Ctrl+C`.

## Configurar a Brave Search

A chave da Brave é opcional. Sem ela, o servidor usa apenas a Wikipédia.

Obtenha uma chave em:

- https://brave.com/search/api/

No PowerShell, configure a chave somente na sessão atual:

```powershell
$env:BRAVE_API_KEY = "COLOQUE_AQUI_SUA_CHAVE"
java --add-modules jdk.httpserver -cp .\backend\out metasearch.Main
```

A variável não é gravada permanentemente e a chave não fica no código-fonte.

Para gravar a chave no perfil atual do Windows:

```powershell
[Environment]::SetEnvironmentVariable(
    "BRAVE_API_KEY",
    "COLOQUE_AQUI_SUA_CHAVE",
    "User"
)
```

Feche e abra novamente o PowerShell. Depois, execute apenas o comando `java`.

Para remover a chave configurada no usuário:

```powershell
[Environment]::SetEnvironmentVariable("BRAVE_API_KEY", $null, "User")
```

Não compartilhe sua chave nem a inclua em arquivos HTML, JavaScript, prints ou commits.

## Executar em macOS ou Linux

Depois de instalar o JDK 21 ou superior, abra o terminal na raiz do projeto e execute:

```bash
sources=$(find backend/src/main/java -name "*.java")
mkdir -p backend/out
javac --release 21 --add-modules jdk.httpserver \
  -encoding UTF-8 \
  -d backend/out \
  $sources

java --add-modules jdk.httpserver \
  -cp backend/out \
  metasearch.Main
```

Com Brave configurada:

```bash
export BRAVE_API_KEY="COLOQUE_AQUI_SUA_CHAVE"
java --add-modules jdk.httpserver -cp backend/out metasearch.Main
```

Abra http://localhost:8080/ no navegador.

## Usar em outro computador da mesma rede

O servidor escuta na porta `8080` e pode ser acessado por outros dispositivos da mesma rede.

Descubra o endereço IPv4 do computador servidor no Windows:

```powershell
ipconfig
```

Procure o endereço indicado em **Endereço IPv4** da conexão ativa. No outro computador ou celular, abra:

```text
http://IP_DO_SERVIDOR:8080/
```

Exemplo:

```text
http://192.168.0.25:8080/
```

No servidor Windows, caso o firewall bloqueie o acesso, execute o PowerShell como administrador e permita temporariamente ou permanentemente a porta:

```powershell
netsh advfirewall firewall add rule `
  name="MetaBuscador 8080" `
  dir=in `
  action=allow `
  protocol=TCP `
  localport=8080
```

Remova a regra quando não precisar mais:

```powershell
netsh advfirewall firewall delete rule name="MetaBuscador 8080"
```

Use o compartilhamento somente em redes confiáveis. Atualmente o projeto não possui autenticação, HTTPS nem proteção contra abuso.

## API de pesquisa

Endpoint:

```text
GET /search?q=<termo>
```

Exemplo no PowerShell:

```powershell
curl.exe --get "http://localhost:8080/search" `
  --data-urlencode "q=Java"
```

Exemplo de resposta:

```json
{
  "query": "Java",
  "results": [],
  "instantAnswer": null
}
```

A resposta real dependerá dos provedores configurados e das respostas recebidas da internet.

Regras principais:

- Consultas vazias retornam HTTP `400`.
- Consultas com mais de 256 caracteres retornam HTTP `400`.
- Falha em um provedor não impede o outro de responder.
- Falha em todos os provedores retorna HTTP `503`.

## Recursos do navegador

### Pesquisa por voz

Pesquisas por voz precisam de suporte à API de reconhecimento de voz e permissão para usar o microfone. Em muitos navegadores, o recurso funciona de forma mais confiável em `localhost` ou em uma conexão HTTPS.

### Câmera

A câmera exige permissões do navegador e normalmente precisa ser aberta em `localhost` ou HTTPS. A imagem pode ser anexada e visualizada, mas não é enviada ao backend nem usada em uma busca reversa atualmente.

### Acessos rápidos

Os acessos rápidos são armazenados no `localStorage` do navegador. Limpar os dados do site remove esses atalhos.

## Solução de problemas

### `javac` não é reconhecido

- Confirme que o JDK está instalado.
- Procure uma instalação semelhante a `C:\Program Files\Java\jdk-21` ou `C:\Program Files\Eclipse Adoptium\jdk-21...`.
- Adicione a pasta `bin` do JDK à variável `PATH`.
- Abra um novo PowerShell depois de alterar o `PATH`.

### `release 21 not supported`

A versão do JDK instalada é anterior ao Java 21. Instale JDK 21 ou superior e confira `javac -version`.

### `Não foi possível localizar index.html`

Execute o servidor a partir da raiz do projeto ou a partir de uma pasta que tenha o projeto como ancestral.

O servidor procura `index.html` a partir do diretório atual e percorre os diretórios superiores.

### `Não foi possível conectar ao backend`

- Confirme que o comando Java continua em execução no terminal.
- Abra http://localhost:8080/search?q=teste.
- Confirme que a porta `8080` não está sendo usada por outro processo.
- Não abra a página HTML diretamente pelo arquivo. Use o servidor HTTP Java.

### Nenhum resultado da Brave aparece

- Confira se `BRAVE_API_KEY` está definida na mesma sessão usada para iniciar o Java.
- Verifique se a chave está ativa.
- Confira sua conexão com a internet.
- A Wikipédia continua disponível como fonte alternativa.

### Porta 8080 ocupada

Feche o programa que está usando a porta ou altere a constante `PORT` em:

```text
backend/src/main/java/metasearch/Main.java
```

Depois recompile o projeto e reinicie o servidor. Se a porta mudar, atualize as URLs do navegador e da API.

## Segurança e privacidade

- A chave da Brave é enviada apenas nas requisições do servidor ao provedor da Brave.
- O navegador não recebe nem vê a chave.
- A consulta é armazenada temporariamente em um cache em memória por até 10 minutos.
- Consultas são enviadas aos provedores externos Brave e Wikipédia.
- O servidor não usa autenticação.
- O servidor não deve ser exposto diretamente à internet sem HTTPS, restrição de origem, limite de requisições e controle de acesso.
