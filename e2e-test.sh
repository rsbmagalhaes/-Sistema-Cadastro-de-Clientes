#!/bin/bash
# Teste ponta a ponta contra http://127.0.0.1:8080 (servidor + MySQL local).
# Requer: usuario admin/admin123 em tb_login e tabelas vazias (ver schema.sql).
# Usa `mysql -uroot` para conferir o estado do banco.
B=http://127.0.0.1:8080
CJ=$(mktemp)
BODY=$(mktemp)
PASS=0; FAIL=0
ok()   { echo "PASS  $1"; PASS=$((PASS+1)); }
bad()  { echo "FAIL  $1 -> $2"; FAIL=$((FAIL+1)); }
code() { curl -s -o "$BODY" -w '%{http_code}' -b "$CJ" -c "$CJ" "$@"; }
check(){ [ "$2" = "$3" ] && ok "$1" || bad "$1" "esperado $2, obtido $3"; }
has()  { grep -q -- "$2" "$BODY" && ok "$1" || bad "$1" "texto '$2' ausente"; }
csrf() { curl -s -b "$CJ" -c "$CJ" "$B$1" | grep -o 'name="_csrf" value="[^"]*"' | head -1 | sed 's/.*value="//;s/"//'; }
sql()  { mysql -N -uroot -e "$1"; }

check "GET /pessoas sem login redireciona" 303 "$(code $B/pessoas)"
check "POST /login sem CSRF = 403" 403 "$(code -d 'login=admin&senha=admin123' $B/login)"

T=$(csrf /login)
check "login com senha errada = 401" 401 "$(code --data-urlencode "_csrf=$T" -d 'login=admin&senha=errada' $B/login)"

T=$(csrf /login)
check "login valido = 303" 303 "$(code --data-urlencode "_csrf=$T" -d 'login=admin&senha=admin123' $B/login)"
check "listagem acessivel apos login" 200 "$(code $B/pessoas)"
has "listagem renderiza" "Listagem"

T=$(csrf /pessoas/nova)
check "cadastro CPF invalido = 422" 422 "$(code --data-urlencode "_csrf=$T" -d 'nome=Maria&cpf=123&nasc=01/02/1990&sexo=F&logradouro=RuaA&bairro=Centro&cidade=Recife&numero=10&cep=50000000&uf=17' $B/pessoas/nova)"
has "mensagem de CPF" "11 d"

T=$(csrf /pessoas/nova)
check "cadastro valido = 303" 303 "$(code --data-urlencode "_csrf=$T" --data-urlencode 'nome=Maria Silva' -d 'cpf=12345678901&nasc=01/02/1990&sexo=F' --data-urlencode 'logradouro=Rua das Flores' -d 'bairro=Centro&cidade=Recife&numero=10&cep=50000000&uf=17' $B/pessoas/nova)"
code $B/pessoas >/dev/null
has "pessoa aparece na listagem" "Maria Silva"
ID=$(sql "select max(id_pessoa) from curso_devmedia.tb_pessoa")

check "consulta por nome = 200" 200 "$(code "$B/consulta?nome=Maria&sexo=F&ordem=cpf")"
has "consulta encontra Maria" "Maria Silva"
check "consulta CPF nao numerico = 400" 400 "$(code "$B/consulta?cpf=abc")"

check "GET editar = 200" 200 "$(code $B/pessoas/$ID/editar)"
T=$(csrf /pessoas/$ID/editar)
check "editar = 303" 303 "$(code --data-urlencode "_csrf=$T" --data-urlencode 'nome=Maria Souza' -d 'cpf=12345678901&nasc=01/02/1990&sexo=F' --data-urlencode 'logradouro=Rua Nova' -d 'bairro=Centro&cidade=Olinda&numero=11&cep=50000001&uf=17' $B/pessoas/$ID/editar)"
code $B/pessoas >/dev/null
has "nome atualizado" "Maria Souza"
[ "$(sql "select cidade from curso_devmedia.tb_endereco e join curso_devmedia.tb_pessoa p on p.cod_endereco=e.id_endereco where p.id_pessoa=$ID")" = "Olinda" ] && ok "endereco atualizado no banco" || bad "endereco atualizado no banco" "cidade != Olinda"

check "GET confirmar exclusao = 200" 200 "$(code $B/pessoas/$ID/excluir)"
T=$(csrf /pessoas/$ID/excluir)
check "excluir = 303" 303 "$(code --data-urlencode "_csrf=$T" $B/pessoas/$ID/excluir)"
[ "$(sql "select count(*) from curso_devmedia.tb_pessoa where id_pessoa=$ID")" = "0" ] && ok "pessoa removida do banco" || bad "pessoa removida do banco" "ainda existe"
[ "$(sql "select count(*) from curso_devmedia.tb_endereco")" = "0" ] && ok "endereco removido junto" || bad "endereco removido junto" "orfao"

H=$(sql "select senha from curso_devmedia.tb_login where nome='admin'")
[ "$H" != "admin123" ] && ok "senha regravada como hash" || bad "senha regravada como hash" "continua em texto puro"

T=$(csrf /pessoas)
check "logout = 303" 303 "$(code --data-urlencode "_csrf=$T" -X POST $B/logout)"
check "apos logout volta ao login" 303 "$(code $B/pessoas)"

T=$(csrf /login)
check "SQL injection no login = 401" 401 "$(code --data-urlencode "_csrf=$T" --data-urlencode "login=' or '1'='1" -d 'senha=x' $B/login)"

echo "---- $PASS passaram, $FAIL falharam"
rm -f "$CJ" "$BODY"
[ $FAIL -eq 0 ]
