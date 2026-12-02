"""Geração de insights estruturados em linguagem natural a partir dos indicadores da carteira."""
from __future__ import annotations


def brl(valor) -> str:
    """Formata um número no padrão monetário brasileiro (ex.: R$ 1.234,50)."""
    if valor is None:
        return "—"
    s = f"{valor:,.2f}".replace(",", "X").replace(".", ",").replace("X", ".")
    return f"R$ {s}"


def _virg(x) -> str:
    """Substitui o ponto decimal por vírgula para exibição em português."""
    return str(x).replace(".", ",")


def _clientes_txt(n: int) -> str:
    return f"{n} cliente" if n == 1 else f"{n} clientes"


def gerar_insights(resumo, por_segmento, por_nivel, por_consultor, por_servico, por_mes, correlacao) -> list[dict[str, str]]:
    """Transforma os resultados estatísticos em objetos estruturados (tipo, título e texto)."""
    ins: list[dict[str, str]] = []

    if por_segmento:
        top = por_segmento[0]
        ins.append({
            "tipo": "oportunidade",
            "titulo": "Concentração por segmento",
            "texto": (
                f"O segmento {top['segmento']} concentra a maior carteira: "
                f"{_clientes_txt(top['clientes'])} ({_virg(top['percentual'])}% da base e "
                f"{_virg(top['percentualFaturamento'])}% do faturamento)."
            ),
        })

    media, mediana = resumo.get("media"), resumo.get("mediana")
    if media and mediana:
        if media > mediana * 1.15:
            ins.append({
                "tipo": "atencao",
                "titulo": "Distribuição de faturamento",
                "texto": (
                    f"A média de faturamento ({brl(media)}) é maior que a mediana ({brl(mediana)}): "
                    "poucos clientes muito grandes puxam a média para cima, então a mediana descreve melhor o cliente típico."
                ),
            })
        elif media < mediana * 0.85:
            ins.append({
                "tipo": "atencao",
                "titulo": "Distribuição de faturamento",
                "texto": (
                    f"A média de faturamento ({brl(media)}) está abaixo da mediana ({brl(mediana)}): "
                    "alguns clientes de menor porte puxam a média para baixo, mantendo a maior parte da carteira acima da média."
                ),
            })
        else:
            ins.append({
                "tipo": "oportunidade",
                "titulo": "Distribuição de faturamento",
                "texto": f"Média ({brl(media)}) e mediana ({brl(mediana)}) são próximas: a carteira é equilibrada.",
            })

    a = next((n for n in por_nivel if n["nivel"] == "A"), None)
    if a:
        participacao = (
            f"com apenas {_virg(a['percentual'])}% da base"
            if a["percentual"] < 50
            else f"representando {_virg(a['percentual'])}% da base"
        )
        ins.append({
            "tipo": "oportunidade",
            "titulo": "Participação da carteira nível A",
            "texto": (
                f"Os {_clientes_txt(a['clientes'])} nível A representam "
                f"{_virg(a['percentualFaturamento'])}% do faturamento total, {participacao}."
            ),
        })

    if por_consultor:
        maior = max(por_consultor, key=lambda c: c["faturamentoTotal"] or 0)
        ins.append({
            "tipo": "oportunidade",
            "titulo": "Liderança comercial por consultor",
            "texto": (
                f"{maior['consultor']} é o consultor com maior faturamento sob gestão "
                f"({brl(maior['faturamentoTotal'])}, {_clientes_txt(maior['clientes'])})."
            ),
        })

    if por_servico:
        s = por_servico[0]
        ins.append({
            "tipo": "oportunidade",
            "titulo": "Serviço de maior adesão",
            "texto": (
                f"{s['servico']} é o serviço mais contratado: presente em "
                f"{_clientes_txt(s['contratos'])} ({_virg(s['percentual'])}%)."
            ),
        })

    if por_mes:
        pico = max(e["clientes"] for e in por_mes)
        meses = [f"{e['mes'][5:]}/{e['mes'][:4]}" for e in por_mes if e["clientes"] == pico]
        if len(meses) <= 3:
            ins.append({
                "tipo": "oportunidade",
                "titulo": "Sazonalidade de contratações",
                "texto": f"O pico de contratações foi em {', '.join(meses)} ({pico} por mês).",
            })
        else:
            ins.append({
                "tipo": "oportunidade",
                "titulo": "Sazonalidade de contratações",
                "texto": f"As contratações ficaram distribuídas ao longo do tempo: no máximo {pico} por mês, repetido em {len(meses)} meses.",
            })

    if correlacao.get("pearson") is not None and correlacao.get("interpretacao"):
        is_neg = "negativa" in correlacao["interpretacao"].lower()
        ins.append({
            "tipo": "atencao" if is_neg else "oportunidade",
            "titulo": "Relação entre serviços e faturamento",
            "texto": correlacao["interpretacao"].rstrip(".") + f" (r = {_virg(correlacao['pearson'])}).",
        })

    return ins
