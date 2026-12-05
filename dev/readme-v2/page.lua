-- The page layout's art: panels in the banner's sky blue with its navy ink, leaf lettering. 1 texel = 2 px on 768.
--   aseprite -b --script dev/readme-v2/page.lua
local WS = "/home/emppu/Projects/Minecraft Datapacks/"
dofile(WS .. ".claude/skills/pack-icon-animation/assets/pixel_art.lua")
local OUT = WS .. "mods/Timber/dev/readme-v2/page/"
local key = PA.key

local INK, BLUE, BLUE_HI, BLUE_LO = "#1B1530", "#4B98D8", "#7CBBEA", "#3B7CBE"
local LEAF = { "#F2FFC0", "#C3EA6C", "#C3EA6C", "#C3EA6C", "#8ED14E", "#8ED14E", "#8ED14E", "#5BB23E", "#5BB23E", "#5BB23E" }
local WHITE, CREAM = "#FFFFFF", "#F2FFC0"

local function rect(c, x, y, w, h, col) for j = y, y + h - 1 do for i = x, x + w - 1 do c[key(i, j)] = col end end end
local function hole(c, x, y, w, h) for j = y, y + h - 1 do for i = x, x + w - 1 do c[key(i, j)] = nil end end end
local function save(c, name, w, h) PA.save_pixels(OUT .. name, w, h, c) end
local function rounded(c, x, y, w, h, col)
  rect(c, x + 2, y, w - 4, h, col)
  rect(c, x + 1, y + 1, w - 2, h - 2, col)
  rect(c, x, y + 2, w, h - 4, col)
end
local function panel(c, x, y, w, h)
  rounded(c, x, y, w, h, INK)
  rounded(c, x + 1, y + 1, w - 2, h - 2, BLUE)
  rect(c, x + 3, y + 1, w - 6, 1, BLUE_HI)
  rect(c, x + 3, y + h - 2, w - 6, 1, BLUE_LO)
end

local function layout(text, big, x, y)
  return PA.layout(text, big and PA.TITLE or PA.SMALL, big and 2 or 1, big and 4 or 3, x, y)
end
local function width(text, big) local _, r = layout(text, big, 0, 0); return r end
-- lettering with a 1-texel ink outline and a 1-texel drop, like the section titles
local function write(c, text, cx, y, col, big)
  local x = cx - width(text, big) // 2
  local mask = layout(text, big, x, y)
  for k in pairs(mask) do
    local px, py = k % 4096, k // 4096
    for dy = -1, 2 do for dx = -1, 1 do if not mask[key(px + dx, py + dy)] then c[key(px + dx, py + dy)] = INK end end end
  end
  for k, v in pairs(mask) do c[k] = big and LEAF[v[1]] or col end
end

local function frame(name, window, head, sub)
  local h = window + 35
  local c = {}
  panel(c, 0, 0, 384, h)
  rect(c, 1, 2, 382, window + 1, INK)
  hole(c, 2, 2, 380, window)
  write(c, head, 192, window + 8, nil, true)
  write(c, sub, 192, window + 23, WHITE, false)
  save(c, name, 384, h)
end
frame("hero", 214, "CHOP A LOG WITH AN AXE", "SNEAK TO BREAK JUST ONE")
frame("giant", 214, "GIANTS TOO", "BIGGER TREES FALL SLOWER")
frame("chop", 214, "CHOP MODE", "OPTIONAL: SEVERAL CHOPS PER TREE")
frame("house", 214, "BUILDS ARE SAFE", "PLACED LOGS STAY PUT")
frame("settings", 202, "AND MORE TO SWITCH ON", "POOF FALL, FALLEN TRUNKS, REPLANTING. EACH WITH A PREVIEW.")

local function columns(name, h, cols)
  local c = {}
  panel(c, 0, 0, 384, h)
  local w = 384 // #cols
  for i, f in ipairs(cols) do
    local cx = (i - 1) * w + w // 2
    if i > 1 then rect(c, (i - 1) * w, 5, 1, h - 10, BLUE_HI) end
    if f[2] then
      write(c, f[1], cx, 8, CREAM, false)
      write(c, f[2], cx, 20, WHITE, false)
    else
      write(c, f[1], cx, (h - 7) // 2, WHITE, false)
    end
  end
  save(c, name, 384, h)
end
columns("also", 21, { { "ANY TREE, MODDED ONES TOO" }, { "BONKS MOBS, NEVER PLAYERS" } })
columns("facts", 35, { { "NO CLIENT MOD", "EVERYONE SEES IT" }, { "RESPECTS CLAIMS", "LAND STAYS SAFE" },
  { "CRASH SAFE", "LOOT IS NOT LOST" } })

do -- loader and version tags
  local c = {}
  local function row(items, y, col)
    local total = -4
    for _, s in ipairs(items) do total = total + width(s, false) + 16 end
    local x = 192 - total // 2
    for _, s in ipairs(items) do
      local w = width(s, false) + 12
      panel(c, x, y, w, 15)
      write(c, s, x + w // 2, y + 4, col, false)
      x = x + w + 4
    end
  end
  row({ "FABRIC", "QUILT", "FORGE", "NEOFORGE" }, 0, CREAM)
  row({ "1.20.1", "1.21.1", "1.21.11", "26.1.2", "26.2", "26.3" }, 18, WHITE)
  save(c, "tags", 384, 33)
end
