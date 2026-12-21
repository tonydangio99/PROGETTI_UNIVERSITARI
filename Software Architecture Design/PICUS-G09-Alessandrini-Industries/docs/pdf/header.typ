// Tabelle: testo piccolo, allineato a sinistra, spezzabili tra le pagine.
#show figure.where(kind: table): set block(breakable: true)
#show table: set text(size: 8pt)
#show table: set par(justify: false)
#show table.cell: set align(left)
#set table(inset: 4pt, stroke: (x, y) => if y > 0 { (top: 0.3pt + luma(200)) })
// Codice inline: consente di andare a capo dopo . / _ e tra minuscola e maiuscola.
#show raw.where(block: false): it => {
  show regex("[./_-]|[a-z][A-Z]"): m => {
    let s = m.text
    if s.len() == 2 { s.at(0) + sym.zws + s.at(1) } else { s + sym.zws }
  }
  it
}
