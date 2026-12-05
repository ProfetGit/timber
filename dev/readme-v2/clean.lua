-- Calm version of the description art: flat navy panels, one thin border, pixel lettering. No textures, no ornaments.
-- Texel size (shown as 4 px on 1536 px width).  aseprite -b --script dev/readme-v2/clean.lua
local WS = "/home/emppu/Projects/Minecraft Datapacks/"
dofile(WS .. ".claude/skills/pack-icon-animation/assets/pixel_art.lua")
local OUT = WS .. "mods/Timber/dev/readme-v2/clean/"
local key = PA.key

local INK, FILL, LINE = "#14121F", "#212638", "#3B4663"
local GREEN_HI, GREEN, GREEN_LO = "#C3EA6C", "#8ED14E", "#3F8F3A"
local WHITE, MUTED = "#F4F6FB", "#AEB8D0"

local function new() return {} end
local function set(c, x, y, col) c[key(x, y)] = col end
local function rect(c, x, y, w, h, col) for j = y, y + h - 1 do for i = x, x + w - 1 do set(c, i, j, col) end end end
local function hole(c, x, y, w, h) for j = y, y + h - 1 do for i = x, x + w - 1 do c[key(i, j)] = nil end end end
local function save(c, name, w, h) PA.save_pixels(OUT .. name, w, h, c) end

-- a panel with stepped 2-texel corners: ink edge, a thin lighter line inside it, flat fill
local function rounded(c, x, y, w, h, col)
  rect(c, x + 2, y, w - 4, h, col)
  rect(c, x + 1, y + 1, w - 2, h - 2, col)
  rect(c, x, y + 2, w, h - 4, col)
end
local function panel(c, x, y, w, h)
  rounded(c, x, y, w, h, INK)
  rounded(c, x + 1, y + 1, w - 2, h - 2, LINE)
  rect(c, x + 2, y + 2, w - 4, h - 4, FILL)
end

local function layout(text, big, x, y)
  return PA.layout(text, big and PA.TITLE or PA.SMALL, big and 2 or 1, big and 4 or 3, x, y)
end
local function width(text, big) local _, r = layout(text, big, 0, 0); return r end
-- lettering with a single 1-texel drop shadow, like the game's own text
local function write(c, text, cx, y, col, big)
  local mask = layout(text, big, cx - width(text, big) // 2, y)
  for k in pairs(mask) do
    local x, yy = k % 4096, k // 4096
    if not mask[key(x + 1, yy + 1)] then set(c, x + 1, yy + 1, INK) end
  end
  for k, v in pairs(mask) do c[k] = (big and v[1] <= 4) and GREEN_HI or col end
end

-- section heading: green lettering with an ink edge (reads on light and dark pages) between two short rules
local function heading(name, text)
  local c = new()
  local w = width(text, true)
  local x = 192 - w // 2
  for _, side in ipairs { { x - 52, x - 12 }, { x + w + 11, x + w + 51 } } do
    rect(c, side[1], 7, side[2] - side[1], 3, INK)
    rect(c, side[1] + 1, 8, side[2] - side[1] - 2, 1, GREEN_LO)
  end
  local mask = layout(text, true, x, 3)
  for k in pairs(mask) do
    local px, py = k % 4096, k // 4096
    for dy = -1, 2 do for dx = -1, 1 do if not mask[key(px + dx, py + dy)] then set(c, px + dx, py + dy, INK) end end end
  end
  for k, v in pairs(mask) do c[k] = v[1] <= 4 and GREEN_HI or GREEN end
  save(c, "head_" .. name, 384, 17)
end
heading("features", "FEATURES")
heading("extras", "EXTRAS")
heading("servers", "SERVER FRIENDLY")
heading("settings", "SETTINGS")
heading("more", "MORE MODS")

-- clip card 190 x 138: window 186 x 105 at (2, 2), caption under it
local function card(name, head, sub)
  local c = new()
  panel(c, 0, 0, 190, 138)
  hole(c, 2, 2, 186, 105)
  rect(c, 2, 107, 186, 1, INK)
  write(c, head, 95, 113, GREEN, true)
  write(c, sub, 95, 127, MUTED, false)
  save(c, "card_" .. name, 190, 138)
end
card("any", "ANY TREE", "MODDED ONES TOO")
card("giants", "GIANTS TOO", "BIGGER FALLS SLOWER")
card("builds", "BUILDS ARE SAFE", "PLACED LOGS STAY PUT")
card("bonk", "BONKS MOBS", "NEVER PLAYERS")
card("chop", "CHOP MODE", "SEVERAL CHOPS PER TREE")
card("poof", "POOF", "GONE IN ONE CLOUD")
card("stays", "STAYS DOWN", "CHOP THE FALLEN TRUNK")
card("replant", "REPLANT", "FREE SAPLING IN THE STUMP")

do -- the big clip 384 x 208: window 380 x 182, caption under it
  local c = new()
  panel(c, 0, 0, 384, 208)
  hole(c, 2, 2, 380, 182)
  rect(c, 2, 184, 380, 1, INK)
  write(c, "CHOP A LOG WITH AN AXE", 192, 187, WHITE, false)
  write(c, "SNEAK TO BREAK JUST ONE", 192, 198, MUTED, false)
  save(c, "hero", 384, 208)
end

do -- settings screenshot 384 x 221: window 380 x 202
  local c = new()
  panel(c, 0, 0, 384, 221)
  hole(c, 2, 2, 380, 202)
  rect(c, 2, 204, 380, 1, INK)
  write(c, "OPEN IT FROM THE GAME MENU. EVERY OPTION HAS A PREVIEW.", 192, 209, MUTED, false)
  save(c, "settings", 384, 221)
end

do -- six plain facts, 384 x 62
  local c = new()
  panel(c, 0, 0, 384, 62)
  local facts = {
    { "NO CLIENT MOD", "EVERYONE SEES IT" }, { "RESPECTS CLAIMS", "LAND STAYS SAFE" },
    { "CRASH SAFE", "LOOT IS NOT LOST" }, { "FAIR AXE WEAR", "UNBREAKING COUNTS" },
    { "ONE TREE AT A TIME", "NEIGHBOURS STAY" }, { "FALLS CLEAR", "AWAY FROM YOU" },
  }
  rect(c, 128, 7, 1, 48, LINE); rect(c, 256, 7, 1, 48, LINE); rect(c, 10, 31, 364, 1, LINE)
  for i, f in ipairs(facts) do
    local cx, y = 64 + ((i - 1) % 3) * 128, 9 + ((i - 1) // 3) * 29
    write(c, f[1], cx, y, GREEN, false)
    write(c, f[2], cx, y + 10, MUTED, false)
  end
  save(c, "facts", 384, 62)
end

do -- loader and version tags, 384 x 29
  local c = new()
  local function row(items, y, col)
    local total = -3
    for _, s in ipairs(items) do total = total + width(s, false) + 13 end
    local x = 192 - total // 2
    for _, s in ipairs(items) do
      local w = width(s, false) + 10
      panel(c, x, y, w, 13)
      write(c, s, x + w // 2, y + 3, col, false)
      x = x + w + 3
    end
  end
  row({ "FABRIC", "QUILT", "FORGE", "NEOFORGE" }, 0, WHITE)
  row({ "1.20.1", "1.21.1", "1.21.11", "26.1.2", "26.2", "26.3" }, 16, MUTED)
  save(c, "tags", 384, 29)
end
