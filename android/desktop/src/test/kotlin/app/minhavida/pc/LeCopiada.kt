package app.minhavida.pc

import app.minhavida.novo.pc.Copiado

/** Diz como o programa lê o que está copiado agora: para as provas com a área de transferência de verdade de cada sistema (ferramentas/roteiros/colar.pc.sh, ferramentas/pc). Os testes comuns nunca a tocam. */
object LeCopiada { @JvmStatic fun main(a: Array<String>) { val c = Copiado.agora(); val l = c?.pega().orEmpty(); println("LIDO como=${c?.como} arquivos=${l.size} " + l.joinToString { u -> val f = u.arquivo!!; f.name.substringBefore(' ') + "." + f.extension + " " + javax.imageio.ImageIO.read(f)?.let { i -> "${i.width}x${i.height} canto=" + Integer.toHexString(i.getRGB(0, 0)) + " meio=" + Integer.toHexString(i.getRGB(i.width / 2, i.height / 2)) } }); System.exit(0) } }
