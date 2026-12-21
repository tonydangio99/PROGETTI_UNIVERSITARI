-- Sostituisce ogni blocco ```mermaid con un'immagine generata da mmdc.
local n = 0
function CodeBlock(el)
  if not el.classes:includes("mermaid") then return nil end
  n = n + 1
  local dir = os.getenv("MERMAID_OUT") or os.getenv("TMPDIR") or "/tmp"
  local src = string.format("%s/diagram-%d.mmd", dir, n)
  local out = string.format("%s/diagram-%d.png", dir, n)
  local f = assert(io.open(src, "w")); f:write(el.text); f:close()
  local ok = os.execute(string.format("mmdc -q -s 3 -b white -i %q -o %q", src, out))
  if not ok then io.stderr:write("mermaid: errore sul diagramma " .. n .. "\n"); return nil end
  return pandoc.Para({ pandoc.Image({}, out) })
end
