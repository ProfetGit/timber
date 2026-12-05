-- Timber description art, drawn at texel size (the composer scales x4 onto the 1536 px page width).
-- Run: aseprite -b --script dev/readme-v2/art.lua
local WS = "/home/emppu/Projects/Minecraft Datapacks"
dofile(WS .. "/.claude/skills/pack-icon-animation/assets/pixel_art.lua")
local OUT = WS .. "/mods/Timber/dev/readme-v2/art/"
local SPR = WS .. "/packs/Timber/dev/icon/sprites/"
local floor, abs, max, min = math.floor, math.abs, math.max, math.min

local INK = "#1B1530"
local BARK = { "#2B1712", "#43251A", "#633922", "#85522E", "#A8703C", "#C8944F", "#E2B66A" }
local BOARD = { seam = "#24130E", lo = "#34201A", base = "#43291D", hi = "#553524" }
local LEAF = { "#0F3325", "#17492D", "#236B33", "#378F38", "#5BB23E", "#8ED14E", "#C3EA6C" }
local WOOD = { "#6E4730", "#9E6C36", "#C99A58", "#E8C27E", "#F5DDB0" }
local IRON = { "#2A2E3A", "#6E7486", "#A8AEBC", "#CDD2DC", "#EEF1F5", "#FFFFFF" }
local GOLD = { "#7A3510", "#B3561A", "#E8891C", "#FBB829", "#FFE14D", "#FFF7BD" }
local BLUE = { "#1F3A66", "#2F6FA3", "#4B98D8", "#7FC0EE", "#C4E6FA" }
local RED = { "#4A0B24", "#8E1530", "#C9272E", "#E84A3A", "#FF7F5E" }
local CREAM, WHITE = "#F5DDB0", "#FFFFFF"
local LETTER = { "#F2FFC0", "#C3EA6C", "#C3EA6C", "#C3EA6C", "#8ED14E", "#8ED14E", "#8ED14E", "#5BB23E", "#5BB23E", "#5BB23E" }
local LETTER_EX = { "#236B33", "#17492D" }

-- canvas ------------------------------------------------------------------------------------------------------------
local function canvas(w, h) return { w = w, h = h, px = {} } end
local function set(c, x, y, col)
  if x >= 0 and y >= 0 and x < c.w and y < c.h then c.px[y * 4096 + x] = col end
end
local function get(c, x, y)
  if x < 0 or y < 0 or x >= c.w or y >= c.h then return nil end
  return c.px[y * 4096 + x]
end
local function rect(c, x, y, w, h, col)
  for j = y, y + h - 1 do for i = x, x + w - 1 do set(c, i, j, col) end end
end
local function clear(c, x, y, w, h)
  for j = y, y + h - 1 do for i = x, x + w - 1 do c.px[j * 4096 + i] = nil end end
end
local function blit(dst, src, ox, oy)
  for k, v in pairs(src.px) do set(dst, ox + k % 4096, oy + k // 4096, v) end
end
local function poly(c, pts, col)
  for y = 0, c.h - 1 do
    local cy, xs = y + 0.5, {}
    for i = 1, #pts do
      local a, b = pts[i], pts[i % #pts + 1]
      if (a[2] <= cy and b[2] > cy) or (b[2] <= cy and a[2] > cy) then
        xs[#xs + 1] = a[1] + (cy - a[2]) / (b[2] - a[2]) * (b[1] - a[1])
      end
    end
    table.sort(xs)
    for i = 1, #xs - 1, 2 do
      for x = floor(xs[i] + 0.5), floor(xs[i + 1] + 0.5) - 1 do set(c, x, y, col) end
    end
  end
end
-- 1 texel ink silhouette around everything opaque
local function outline(c, col)
  local add = {}
  for y = 0, c.h - 1 do
    for x = 0, c.w - 1 do
      if not get(c, x, y) then
        for dy = -1, 1 do for dx = -1, 1 do
          if get(c, x + dx, y + dy) then add[#add + 1] = { x, y } end
        end end
      end
    end
  end
  for _, p in ipairs(add) do set(c, p[1], p[2], col or INK) end
end
-- chunky bevel: a solid shape with a lit top-left rim and a shaded bottom-right rim
local function bevel(w, h, draw, hi, mid, lo, depth)
  local m = canvas(w, h)
  draw(m)
  local out = canvas(w, h)
  depth = depth or 2
  for k in pairs(m.px) do
    local x, y, col = k % 4096, k // 4096, mid
    for d = depth, 1, -1 do
      if not get(m, x + d, y) or not get(m, x, y + d) then col = lo end
    end
    if not get(m, x - 1, y) or not get(m, x, y - 1) then col = hi end
    set(out, x, y, col)
  end
  return out
end
local GOLEM_PATH = WS .. "/tools/ProfetSettings/mod/src/main/resources/assets/profet_settings/textures/gui/sprites/golem.png"
local function save(c, name) PA.save_pixels(OUT .. name, c.w, c.h, c.px) end

-- lettering ---------------------------------------------------------------------------------------------------------
local function width(text, big)
  local _, right = PA.layout(text, big and PA.TITLE or PA.SMALL, big and 2 or 1, big and 4 or 3, 0, 0)
  return right
end
local function title(c, text, cx, y, bands, extrude)
  bands, extrude = bands or LETTER, extrude or LETTER_EX
  local x0 = cx - width(text, true) // 2
  local mask = PA.layout(text, PA.TITLE, 2, 4, x0, y + 1)
  local t = canvas(c.w, c.h)
  for k, v in pairs(mask) do t.px[k] = bands[v[1]] end
  for k in pairs(mask) do
    local x, yy = k % 4096, k // 4096
    for d, col in ipairs(extrude) do
      if not get(t, x, yy + d) then set(t, x, yy + d, col) end
    end
  end
  outline(t)
  blit(c, t, 0, 0)
end
local function small(c, text, cx, y, col)
  local x0 = cx - width(text, false) // 2
  local mask = PA.layout(text, PA.SMALL, 1, 3, x0, y + 1)
  local t = canvas(c.w, c.h)
  for k in pairs(mask) do t.px[k] = col or CREAM end
  outline(t)
  blit(c, t, 0, 0)
end

-- wood, leaves ------------------------------------------------------------------------------------------------------
local function noise(x, y) return ((x * 73 + y * 151 + (x * y) % 17 * 29) % 97) / 97 end

local function board(c, x, y, w, h)
  rect(c, x, y, w, h, BOARD.base)
  local plank = 11
  for j = 0, h - 1 do
    local row, in_row = j // plank, j % plank
    for i = 0, w - 1 do
      local col = BOARD.base
      if in_row == 0 and j > 0 then col = BOARD.seam
      elseif in_row == 1 then col = BOARD.hi
      elseif in_row == plank - 1 then col = BOARD.lo
      else
        local n = noise((i + row * 41) // 7, j)
        if n > 0.86 then col = BOARD.hi elseif n < 0.12 then col = BOARD.lo end
      end
      if (i + row * 53) % 97 == 0 and in_row > 0 then col = BOARD.seam end
      set(c, x + i, y + j, col)
    end
  end
end

-- a bark strip, grooves running along its length
local function bark(c, x, y, w, h, vertical)
  local len, thick = vertical and h or w, vertical and w or h
  for a = 0, len - 1 do
    for t = 0, thick - 1 do
      local col
      if t == 0 then col = BARK[5]
      elseif t == thick - 1 then col = BARK[2]
      else
        col = BARK[3]
        local n = noise(a // 4 + t * 7, t)
        if n > 0.74 then col = BARK[4] elseif n < 0.2 then col = BARK[2] end
        if noise(a // 2, t * 13) > 0.93 then col = BARK[1] end
      end
      if vertical then set(c, x + t, y + a, col) else set(c, x + a, y + t, col) end
    end
  end
end

-- a cut log end: bark rim and growth rings
local function ring_block(c, x, y, s)
  rect(c, x - 1, y - 1, s + 2, s + 2, INK)
  for j = 0, s - 1 do for i = 0, s - 1 do
    local d = min(i, j, s - 1 - i, s - 1 - j)
    local col
    if d == 0 then col = (i == 0 or j == 0) and BARK[5] or BARK[2]
    elseif d == 1 then col = WOOD[4]
    elseif d == 2 then col = WOOD[2]
    elseif d == 3 then col = WOOD[3]
    else col = WOOD[2] end
    set(c, x + i, y + j, col)
  end end
end

local LEAF_L = {
  "......ffff.",
  "....fgggcf.",
  "..fgggccee.",
  "..fggcceed.",
  ".fggceeedd.",
  ".fgceeedd..",
  ".cddddd....",
  "b..........",
}
local function leaf(c, x, y, flipx, flipy, dim)
  local t = canvas(c.w, c.h)
  local map = { b = 2, c = 3, d = 4, e = 5, f = 6, g = 7 }
  for j, row in ipairs(LEAF_L) do
    for i = 1, #row do
      local k = map[row:sub(i, i)]
      if k then
        local px = flipx and (#row - i) or (i - 1)
        local py = flipy and (#LEAF_L - j) or (j - 1)
        set(t, x + px, y + py, LEAF[max(1, k - (dim or 0))])
      end
    end
  end
  outline(t)
  blit(c, t, 0, 0)
end
local function sprig(c, x, y, mirror)
  local s = mirror and -1 or 1
  local function at(dx, dy, fx, fy, dim)
    leaf(c, mirror and (x - dx - 9) or (x + dx), y + dy, mirror ~= fx, fy, dim)
  end
  at(9, -1, false, false, 1)
  at(-4, 5, true, true, 1)
  at(0, -3, true, false, 0)
  at(5, 3, false, true, 0)
end

local function load_png(path)
  local img = Image { fromFile = path }
  local c = canvas(img.width, img.height)
  local pc = app.pixelColor
  local spr_pal = nil
  if img.colorMode == ColorMode.INDEXED then spr_pal = Sprite { fromFile = path } end
  for y = 0, img.height - 1 do
    for x = 0, img.width - 1 do
      local v = img:getPixel(x, y)
      local r, g, b, a
      if spr_pal then
        local col = spr_pal.palettes[1]:getColor(v)
        r, g, b, a = col.red, col.green, col.blue, col.alpha
      else
        r, g, b, a = pc.rgbaR(v), pc.rgbaG(v), pc.rgbaB(v), pc.rgbaA(v)
      end
      if a > 127 then set(c, x, y, string.format("#%02X%02X%02X", r, g, b)) end
    end
  end
  if spr_pal then spr_pal:close() end
  return c
end

-- isometric blocks from the brand textures --------------------------------------------------------------------------
local TEX = {}
for _, n in ipairs { "log_side_left", "log_side_right", "leaves", "leaves_left", "leaves_right", "mini_log_side_left",
  "mini_log_side_right", "mini_log_top", "apple_item" } do TEX[n] = load_png(SPR .. n .. ".png") end
TEX.log_top = canvas(16, 16)
for j = 0, 15 do for i = 0, 15 do
  local d = min(i, j, 15 - i, 15 - j)
  local col = d == 0 and BARK[3] or (d == 1 or d == 4) and WOOD[4] or (d == 2 or d == 5) and WOOD[3]
    or d == 3 and WOOD[2] or WOOD[3]
  set(TEX.log_top, i, j, col)
end end
for _, n in ipairs { "leaves", "leaves_left", "leaves_right" } do
  local m = canvas(8, 8)
  for j = 0, 7 do for i = 0, 7 do set(m, i, j, get(TEX[n], i * 2, j * 2 + (i % 2))) end end
  TEX["mini_" .. n] = m
end

local function cube(c, ox, oy, n, top, left, right)
  for y = 0, 2 * n - 1 do
    for x = 0, 2 * n - 1 do
      local X, Y = x + 0.5, y + 0.5
      local u = Y + (X - n) / 2
      local v = Y - (X - n) / 2
      local col
      if u >= 0 and u < n and v >= 0 and v < n then
        col = get(top, floor(u), floor(v))
      elseif X < n then
        local tv = Y - n / 2 - X / 2
        if tv >= 0 and tv < n then col = get(left, floor(X), floor(tv)) end
      else
        local tu = X - n
        local tv = Y - n + tu / 2
        if tv >= 0 and tv < n then col = get(right, floor(tu), floor(tv)) end
      end
      if col then set(c, ox + x, oy + y, col) end
    end
  end
end
local function logcube(c, x, y, n)
  if n == 16 then cube(c, x, y, 16, TEX.log_top, TEX.log_side_left, TEX.log_side_right)
  else cube(c, x, y, 8, TEX.mini_log_top, TEX.mini_log_side_left, TEX.mini_log_side_right) end
end
local function leafcube(c, x, y, n)
  if n == 16 then cube(c, x, y, 16, TEX.leaves, TEX.leaves_left, TEX.leaves_right)
  else cube(c, x, y, 8, TEX.mini_leaves, TEX.mini_leaves_left, TEX.mini_leaves_right) end
end
local function tree(c, ox, oy)
  local cells = { { 0, 0, 0, logcube }, { 0, 0, 1, logcube } }
  for _, p in ipairs { { -1, 0 }, { 0, -1 }, { 0, 0 }, { 1, 0 }, { 0, 1 } } do cells[#cells + 1] = { p[1], p[2], 2, leafcube } end
  cells[#cells + 1] = { 0, 0, 3, leafcube }
  table.sort(cells, function(a, b) return a[1] + a[2] + a[3] < b[1] + b[2] + b[3] end)
  for _, q in ipairs(cells) do
    q[4](c, ox + (q[1] - q[2]) * 8, oy + (q[1] + q[2]) * 4 - q[3] * 8, 8)
  end
end

-- icons, all on 56 x 48 ---------------------------------------------------------------------------------------------
local IW, IH = 56, 48
local ICON = {}
local function icon(name, draw) local c = canvas(IW, IH); draw(c); ICON[name] = c end

-- Scale2x: doubles a sprite keeping its stepped diagonals, so the banner's own axe stays the same axe
local function epx(src)
  local c = canvas(src.w * 2, src.h * 2)
  for y = 0, src.h - 1 do
    for x = 0, src.w - 1 do
      local P, A, B = get(src, x, y), get(src, x, y - 1), get(src, x + 1, y)
      local Cc, D = get(src, x - 1, y), get(src, x, y + 1)
      local q = { P, P, P, P }
      if Cc == A and Cc ~= D and A ~= B then q[1] = A end
      if A == B and A ~= Cc and B ~= D then q[2] = B end
      if D == Cc and D ~= B and Cc ~= A then q[3] = Cc end
      if B == D and B ~= A and D ~= Cc then q[4] = D end
      for i, col in ipairs(q) do
        if col then set(c, 2 * x + (i - 1) % 2, 2 * y + (i - 1) // 2, col) end
      end
    end
  end
  return c
end
local BIG_AXE = epx(load_png(SPR .. "axe_item.png"))
local function axe(c, ox, oy)
  local t = canvas(c.w, c.h)
  blit(t, BIG_AXE, ox, oy)
  outline(t)
  blit(c, t, 0, 0)
end

icon("axe", function(c) axe(c, 14, 0) end)

local function chip(c, x, y)
  local k = canvas(IW, IH)
  rect(k, x, y, 4, 3, WOOD[4]); rect(k, x, y + 2, 4, 1, WOOD[2]); set(k, x + 3, y, WOOD[3])
  outline(k); blit(c, k, 0, 0)
end
icon("chop", function(c)
  local t = canvas(IW, IH)
  logcube(t, 20, 12, 16)
  -- the cut: a wedge out of the left face, pale inside with a darker floor
  poly(t, { { 20, 23 }, { 35, 35 }, { 20, 36 } }, WOOD[4])
  poly(t, { { 20, 31 }, { 35, 35 }, { 20, 36 } }, WOOD[2])
  outline(t)
  blit(c, t, 0, 0)
  -- the axe in the cut: the banner axe mirrored, blade first, kept smaller than the log
  local src = load_png(SPR .. "axe_item.png")
  local ax = canvas(IW, IH)
  for k, v in pairs(src.px) do set(ax, 25 - k % 4096, 19 + k // 4096, v) end
  outline(ax)
  blit(c, ax, 0, 0)
  chip(c, 8, 9); chip(c, 17, 4); chip(c, 2, 18)
end)

icon("sneak", function(c)
  local a = bevel(IW, IH, function(m)
    rect(m, 23, 3, 10, 10, GOLD[4]); poly(m, { { 17, 13 }, { 39, 13 }, { 28, 23 } }, GOLD[4])
  end, GOLD[6], GOLD[4], GOLD[3])
  outline(a); blit(c, a, 0, 0)
  local k = bevel(IW, IH, function(m) rect(m, 6, 27, 44, 18, IRON[3]); rect(m, 5, 28, 46, 16, IRON[3]) end,
    IRON[5], IRON[3], IRON[2], 4)
  outline(k); blit(c, k, 0, 0)
  small(c, "SHIFT", 28, 30, WHITE)
end)

-- grass and chest textures for the iso blocks
local function tex16(fn)
  local t = canvas(16, 16)
  for j = 0, 15 do for i = 0, 15 do set(t, i, j, fn(i, j)) end end
  return t
end
local DIRT = { "#3B2214", "#5A3720", "#7A4D2C", "#9A6A3E" }
local function grass_side(shade)
  return tex16(function(i, j)
    local edge = 4 + ((i * 7) % 3 == 0 and 1 or 0) + ((i % 5 == 2) and 1 or 0)
    if j < edge then return LEAF[(j == 0 and 6 or 5) - shade] end
    local n = noise(i, j * 3)
    return DIRT[max(1, (n > 0.75 and 4 or n < 0.25 and 2 or 3) - shade)]
  end)
end
local GRASS_TOP = tex16(function(i, j)
  local n = noise(i * 2, j)
  if i == 0 or j == 0 then return LEAF[7] end
  return LEAF[n > 0.78 and 7 or n < 0.22 and 5 or 6]
end)
local CHEST = { "#2B1712", "#5E3A22", "#8A5A2E", "#B07A3E", "#D39A52" }
local function chest_face(shade, latch)
  return tex16(function(i, j)
    local k
    if i == 0 or i == 15 or j == 0 or j == 15 or j == 5 then k = 1
    elseif i == 1 or j == 1 or j == 6 then k = 5
    elseif i == 14 or j == 14 or j == 4 then k = 3
    else k = 4 end
    if latch and i >= 6 and i <= 9 and j >= 3 and j <= 9 then
      if i == 6 or i == 9 or j == 3 or j == 9 then return IRON[1] end
      return IRON[i == 7 and 6 or 4]
    end
    return CHEST[max(1, k - shade)]
  end)
end

icon("claims", function(c)
  local t = canvas(IW, IH)
  cube(t, 12, 15, 16, GRASS_TOP, grass_side(1), grass_side(2))
  outline(t); blit(c, t, 0, 0)
  local pole = canvas(IW, IH)
  rect(pole, 22, 3, 3, 21, WOOD[3]); rect(pole, 24, 3, 1, 21, WOOD[1]); rect(pole, 21, 1, 5, 3, GOLD[5])
  outline(pole); blit(c, pole, 0, 0)
  local flag = canvas(IW, IH)
  poly(flag, { { 25, 4 }, { 31, 6 }, { 37, 5 }, { 46, 8 }, { 38, 12 }, { 46, 18 }, { 36, 19 }, { 31, 17 }, { 25, 18 } }, RED[3])
  poly(flag, { { 25, 4 }, { 31, 6 }, { 37, 5 }, { 46, 8 }, { 42, 10 }, { 31, 9 }, { 25, 8 } }, RED[4])
  poly(flag, { { 25, 15 }, { 31, 14 }, { 38, 16 }, { 43, 16 }, { 46, 18 }, { 36, 19 }, { 31, 17 }, { 25, 18 } }, RED[2])
  outline(flag); blit(c, flag, 0, 0)
end)

icon("crash", function(c)
  local t = canvas(IW, IH)
  cube(t, 12, 16, 16, chest_face(0, false), chest_face(1, true), chest_face(2, false))
  outline(t); blit(c, t, 0, 0)
  local m = canvas(IW, IH); logcube(m, 20, 0, 8); outline(m); blit(c, m, 0, 0)
  local a = canvas(IW, IH)
  for _, x in ipairs { 12, 41 } do
    rect(a, x, 5, 3, 6, GOLD[5]); poly(a, { { x - 3, 11 }, { x + 6, 11 }, { x + 1.5, 16 } }, GOLD[5])
  end
  outline(a); blit(c, a, 0, 0)
end)

icon("wear", function(c)
  -- the axe's head and half its handle, clear of the durability bar under it
  local t = canvas(IW, IH)
  blit(t, BIG_AXE, 14, 0)
  clear(t, 0, 33, IW, IH - 33)
  outline(t); blit(c, t, 0, 0)
  rect(c, 6, 38, 44, 8, INK)
  rect(c, 8, 40, 40, 4, "#2A2E3A")
  rect(c, 8, 40, 29, 4, LEAF[5]); rect(c, 8, 40, 29, 1, LEAF[7])
end)

icon("clear", function(c)
  local t = canvas(IW, IH); tree(t, 9, 29); outline(t)
  blit(c, t, 0, 0)
  local a = bevel(IW, IH, function(m)
    poly(m, { { 33, 12 }, { 40, 11 }, { 46, 15 }, { 49, 24 }, { 54, 24 }, { 46, 36 }, { 38, 24 }, { 43, 24 }, { 41, 19 },
      { 33, 18 } }, GOLD[4])
  end, GOLD[6], GOLD[4], GOLD[3])
  outline(a); blit(c, a, 0, 0)
end)

local function bush(c, x, y, w, h, trunk)
  local t = canvas(c.w, c.h)
  rect(t, x + w // 2 - 2, y + h - 1, 4, trunk, BARK[4]); rect(t, x + w // 2, y + h - 1, 2, trunk, BARK[3])
  for j = 0, h - 1 do
    local inset = (j < 2 or j > h - 3) and 3 or (j < 4 or j > h - 5) and 1 or 0
    for i = inset, w - 1 - inset do
      set(t, x + i, y + j, get(i > w * 2 // 3 and TEX.leaves_left or TEX.leaves, i % 16, j % 15))
    end
  end
  outline(t); blit(c, t, 0, 0)
end

local function flat_tree(c, x, y, lean)
  local t = canvas(c.w, c.h)
  local function shear(yy) return floor((y + 40 - yy) * lean + 0.5) end
  for yy = y + 22, y + 40 do
    for i = 0, 5 do set(t, x + 9 + i + shear(yy), yy, get(TEX.log_side_left, 2 + i, (yy - y) % 16) or BARK[3]) end
  end
  for yy = y, y + 24 do
    local inset = (yy < y + 4 or yy > y + 20) and 5 or (yy < y + 8 or yy > y + 17) and 2 or 0
    for i = inset, 23 - inset do
      local tex = i > 15 and TEX.leaves_left or TEX.leaves
      set(t, x + i + shear(yy), yy, get(tex, i % 16, (yy - y) % 15))
    end
  end
  outline(t); blit(c, t, 0, 0)
end

icon("one", function(c)
  flat_tree(c, 2, 5, 0)
  flat_tree(c, 22, 5, 0.24)
  local k = canvas(IW, IH)
  poly(k, { { 3, 34 }, { 7, 31 }, { 10, 34 }, { 18, 26 }, { 21, 30 }, { 10, 43 } }, WHITE)
  outline(k); blit(c, k, -1, 1)
end)

icon("vines", function(c)
  local t = canvas(IW, IH); leafcube(t, 12, 3, 16); outline(t); blit(c, t, 0, 0)
  for _, v in ipairs { { 15, 24, 18 }, { 21, 29, 15 }, { 38, 29, 12 } } do
    local s = canvas(IW, IH)
    for j = 0, v[3] do
      local x = v[1] + ((j // 3) % 2)
      rect(s, x, v[2] + j, 2, 1, LEAF[4])
      if j % 5 == 2 then rect(s, x - 2, v[2] + j, 2, 2, LEAF[6]) end
      if j % 5 == 4 then rect(s, x + 2, v[2] + j, 2, 2, LEAF[5]) end
    end
    outline(s); blit(c, s, 0, 0)
  end
  local pod = bevel(IW, IH, function(m) rect(m, 28, 33, 8, 12, GOLD[2]); rect(m, 27, 35, 10, 8, GOLD[2]) end,
    GOLD[4], GOLD[2], GOLD[1], 3)
  rect(pod, 30, 31, 3, 2, LEAF[3])
  outline(pod); blit(c, pod, 0, 0)
end)

icon("server", function(c)
  for i = 0, 2 do
    local y = 3 + i * 15
    local b = bevel(IW, IH, function(m) rect(m, 8, y, 40, 12, IRON[2]) end, IRON[4], "#5A6074", "#3C4154", 3)
    outline(b); blit(c, b, 0, 0)
    rect(c, 13, y + 4, 3, 3, LEAF[6]); rect(c, 19, y + 4, 3, 3, i == 1 and GOLD[5] or LEAF[6])
    for x = 28, 42, 4 do rect(c, x, y + 3, 2, 6, INK) end
  end
end)

icon("screen", function(c)
  local b = bevel(IW, IH, function(m) rect(m, 3, 2, 50, 36, IRON[3]) end, IRON[5], IRON[3], IRON[2], 3)
  outline(b); blit(c, b, 0, 0)
  local s = canvas(IW, IH)
  rect(s, 7, 6, 42, 28, BLUE[3]); rect(s, 7, 29, 42, 5, LEAF[4]); rect(s, 7, 29, 42, 1, LEAF[6])
  rect(s, 10, 9, 9, 3, WHITE); rect(s, 12, 8, 4, 1, WHITE)
  bush(s, 24, 10, 18, 13, 7)
  outline(s); blit(c, s, 0, 0)
  local foot = bevel(IW, IH, function(m) rect(m, 24, 40, 8, 4, IRON[3]); rect(m, 15, 43, 26, 4, IRON[3]) end,
    IRON[5], IRON[3], IRON[2])
  outline(foot); blit(c, foot, 0, 0)
end)

icon("setups", function(c)
  local cols = { { "#EE9F6A", "#C8743C", "#7E4420" }, { "#9A9392", "#716B69", "#464241" }, { "#9A9392", "#716B69", "#464241" } }
  for i, k in ipairs(cols) do
    local y = 3 + (i - 1) * 15
    local b = bevel(IW, IH, function(m) rect(m, 5, y, 46, 12, k[2]) end, k[1], k[2], k[3], 3)
    outline(b); blit(c, b, 0, 0)
    rect(c, 11, y + 4, 22 - (i % 2) * 5 + i * 3, 3, WHITE)
  end
end)

icon("preview", function(c)
  local b = bevel(IW, IH, function(m) rect(m, 4, 4, 48, 40, IRON[2]) end, IRON[4], "#5A6074", "#3C4154", 3)
  outline(b); blit(c, b, 0, 0)
  rect(c, 8, 8, 40, 32, "#1C1D22")
  bush(c, 15, 11, 24, 18, 10)
  local p = canvas(IW, IH); poly(p, { { 36, 28 }, { 50, 37 }, { 36, 46 } }, "#EE9F6A"); outline(p); blit(c, p, 0, 0)
end)

local GOLEM = WS .. "/tools/ProfetSettings/mod/src/main/resources/assets/profet_settings/textures/gui/sprites/golem.png"
icon("golem", function(c)
  local g = load_png(GOLEM)
  for k, v in pairs(g.px) do
    if tonumber(v:sub(2, 3), 16) < 70 and tonumber(v:sub(4, 5), 16) < 45 then g.px[k] = nil end
  end
  local s = max(1, min((IW - 4) // g.w, (IH - 2) // g.h))
  local ox, oy = (IW - g.w * s) // 2, (IH - g.h * s) // 2
  local t = canvas(IW, IH)
  for k, v in pairs(g.px) do rect(t, ox + (k % 4096) * s, oy + (k // 4096) * s, s, s, v) end
  outline(t); blit(c, t, 0, 0)
end)

-- frames ------------------------------------------------------------------------------------------------------------
-- a bark frame with log-end corners around a see-through window
local function frame(c, x, y, w, h, corner)
  rect(c, x, y, w, 1, INK); rect(c, x, y + h - 1, w, 1, INK); rect(c, x, y, 1, h, INK); rect(c, x + w - 1, y, 1, h, INK)
  bark(c, x + 1, y + 1, w - 2, 4, false)
  bark(c, x + 1, y + h - 5, w - 2, 4, false)
  bark(c, x + 1, y + 5, 4, h - 10, true)
  bark(c, x + w - 5, y + 5, 4, h - 10, true)
  rect(c, x + 5, y + 5, w - 10, 1, INK); rect(c, x + 5, y + h - 6, w - 10, 1, INK)
  rect(c, x + 5, y + 5, 1, h - 10, INK); rect(c, x + w - 6, y + 5, 1, h - 10, INK)
  if corner then
    for _, p in ipairs { { x + 1, y + 1 }, { x + w - 10, y + 1 }, { x + 1, y + h - 10 }, { x + w - 10, y + h - 10 } } do
      ring_block(c, p[1], p[2], 9)
    end
  end
end

-- feature card: 190 x 143, window 178 x 100 at (6, 6)
local function card(name, head, sub)
  local c = canvas(190, 143)
  board(c, 6, 107, 178, 30)
  frame(c, 0, 0, 190, 143, false)
  bark(c, 5, 106, 180, 4, false)
  rect(c, 5, 105, 180, 1, INK); rect(c, 5, 110, 180, 1, INK)
  title(c, head, 95, 112)
  small(c, sub, 95, 128)
  for _, p in ipairs { { 1, 1 }, { 180, 1 }, { 1, 133 }, { 180, 133 }, { 1, 103 }, { 180, 103 } } do ring_block(c, p[1], p[2], 9) end
  save(c, "card_" .. name)
end
card("any", "ANY TREE", "MODDED ONES TOO")
card("giants", "GIANTS TOO", "BIGGER FALLS SLOWER")
card("builds", "BUILDS ARE SAFE", "PLACED LOGS STAY PUT")
card("bonk", "BONKS MOBS", "NEVER PLAYERS")
card("chop", "CHOP MODE", "SEVERAL CHOPS PER TREE")
card("poof", "POOF", "GONE IN ONE CLOUD")
card("stays", "STAYS DOWN", "CHOP THE FALLEN TRUNK")
card("replant", "REPLANT", "FREE SAPLING IN THE STUMP")

local function big_frame(name, h)
  local c = canvas(384, h)
  frame(c, 0, 0, 384, h, true)
  sprig(c, 12, 3, false)
  sprig(c, 372, h - 12, true)
  for _, a in ipairs { { 366, 4 } } do blit(c, TEX.apple_item, a[1], a[2]) end
  save(c, name)
end
big_frame("frame_hero", 190)
-- the settings frame: window for the screenshot, then a caption plate with the golem button
do
  local c = canvas(384, 242)
  board(c, 5, 208, 374, 29)
  frame(c, 0, 0, 384, 242, true)
  rect(c, 5, 204, 374, 1, INK); bark(c, 5, 205, 374, 3, false); rect(c, 5, 208, 374, 1, INK)
  ring_block(c, 1, 202, 9); ring_block(c, 374, 202, 9)
  local g = epx(load_png(GOLEM_PATH))
  local text = "OPEN IT WITH THE GOLEM BUTTON IN THE GAME MENU"
  local tw = width(text, false)
  local x = (384 - tw - g.w - 10) // 2
  blit(c, g, x, 209)
  small(c, text, x + g.w + 10 + tw // 2, 218, CREAM)
  save(c, "frame_settings")
end

-- icon panels
local function panel(name, items)
  local c = canvas(384, 94)
  board(c, 5, 5, 374, 84)
  frame(c, 0, 0, 384, 94, true)
  local cw = 374 // #items
  for i, it in ipairs(items) do
    local x = 5 + (i - 1) * cw
    local cx = x + cw // 2
    if i > 1 then rect(c, x - 1, 10, 1, 74, BOARD.seam); rect(c, x, 10, 1, 74, BOARD.hi) end
    blit(c, ICON[it[1]], cx - IW // 2, 10)
    title(c, it[2], cx, 62)
    small(c, it[3], cx, 78)
  end
  save(c, "panel_" .. name)
end
panel("how", { { "axe", "HOLD AN AXE", "ANY AXE WORKS" }, { "chop", "CHOP ONE LOG", "THE WHOLE TREE FALLS" },
  { "sneak", "SNEAK", "BREAKS ONE LOG ONLY" } })
panel("safe", { { "claims", "CLAIMS", "LAND STAYS SAFE" }, { "crash", "CRASH PROOF", "LOOT IS NOT LOST" },
  { "wear", "FAIR WEAR", "UNBREAKING HELPS" } })
panel("safe2", { { "clear", "FALLS CLEAR", "AWAY FROM YOU" }, { "one", "ONE AT A TIME", "NEIGHBOURS STAND" },
  { "vines", "VINES TOO", "COCOA AND SNOW" } })
panel("install", { { "server", "ON A SERVER", "EVERYONE SEES THE FALL" }, { "screen", "ON YOUR GAME", "EVEN SMOOTHER" } })

-- section signs: a plank board hung on a leafy branch
local function sign(name, text)
  local W, H = 384, 30
  local c = canvas(W, H)
  local b = canvas(W, H)
  local half = width(text, true) // 2 + 13
  local from, to = W // 2 - half - 40, W // 2 + half + 40
  for x = from, to do
    local wob = floor(math.sin(x / 23) * 1.4 + 0.5)
    local y = 13 + wob
    set(b, x, y, BARK[5]); set(b, x, y + 1, BARK[noise(x // 3, 1) > 0.7 and 4 or 3]); set(b, x, y + 2, BARK[3])
    set(b, x, y + 3, BARK[2])
  end
  outline(b); blit(c, b, 0, 0)
  for i = 0, 1 do
    local up = i % 2 == 0
    local x = W // 2 - half - 18 - i * 15
    local wob = floor(math.sin(x / 23) * 1.4 + 0.5)
    leaf(c, x, (up and 5 or 16) + wob, false, not up, 0)
    local m = W - x - 10
    leaf(c, m, (up and 5 or 16) + floor(math.sin(m / 23) * 1.4 + 0.5), true, not up, 0)
  end
  for _, ax in ipairs { from - 10, to - 5 } do
    local a = canvas(W, H); blit(a, TEX.apple_item, ax, 8); outline(a); blit(c, a, 0, 0)
  end
  local x0, w = W // 2 - half, half * 2
  board(c, x0 + 2, 4, w - 4, 22)
  rect(c, x0, 2, w, 1, INK); rect(c, x0, 27, w, 1, INK); rect(c, x0, 2, 1, 26, INK); rect(c, x0 + w - 1, 2, 1, 26, INK)
  bark(c, x0 + 1, 3, w - 2, 3, false); bark(c, x0 + 1, 24, w - 2, 3, false)
  bark(c, x0 + 1, 6, 3, 18, true); bark(c, x0 + w - 4, 6, 3, 18, true)
  for _, p in ipairs { { x0 + 1, 3 }, { x0 + w - 6, 3 }, { x0 + 1, 22 }, { x0 + w - 6, 22 } } do ring_block(c, p[1], p[2], 5) end
  title(c, text, W // 2, 8)
  save(c, "sign_" .. name)
end
sign("how", "HOW TO USE")
sign("features", "FEATURES")
sign("extras", "OPTIONAL EXTRAS")
sign("safe", "NO SURPRISES")
sign("settings", "SETTINGS")
sign("install", "INSTALL")
sign("more", "MORE MODS")

-- loader and version tags
do
  local c = canvas(384, 36)
  local function row(items, y, hi, mid, lo)
    local total = 0
    for _, s in ipairs(items) do total = total + width(s, false) + 14 end
    local x = (384 - total - 4 * (#items - 1)) // 2
    for _, s in ipairs(items) do
      local w = width(s, false) + 14
      local t = bevel(384, 36, function(m) rect(m, x + 1, y, w - 2, 15, mid); rect(m, x, y + 1, w, 13, mid) end, hi, mid, lo, 2)
      outline(t); blit(c, t, 0, 0)
      set(c, x + 2, y + 7, hi); set(c, x + w - 3, y + 7, hi)
      small(c, s, x + w // 2, y + 3, WHITE)
      x = x + w + 4
    end
  end
  row({ "FABRIC", "QUILT", "FORGE", "NEOFORGE" }, 1, BARK[5], BARK[3], BARK[2])
  row({ "1.20.1", "1.21.1", "1.21.11", "26.1.2", "26.2", "26.3" }, 20, LEAF[5], LEAF[3], LEAF[2])
  save(c, "tags")
end

-- every icon on one sheet, for review
do
  local names = {}
  for n in pairs(ICON) do names[#names + 1] = n end
  table.sort(names)
  local c = canvas(7 * (IW + 6) + 6, 2 * (IH + 6) + 6)
  rect(c, 0, 0, c.w, c.h, BOARD.base)
  for i, n in ipairs(names) do blit(c, ICON[n], 6 + ((i - 1) % 7) * (IW + 6), 6 + ((i - 1) // 7) * (IH + 6)) end
  save(c, "review_icons")
end
