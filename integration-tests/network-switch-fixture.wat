(module
  (import "serverlayer" "rect" (func $rect (param i32 i32 i32 i32 i32)))
  (global $selected (mut i32) (i32.const 0))
  (global $world_present (mut i32) (i32.const 0))

  (func (export "world_changed") (param $present i32)
    local.get $present
    global.set $world_present)

  (func $box
    i32.const 12
    i32.const 12
    i32.const 108
    i32.const 42
    global.get $selected
    if (result i32)
      i32.const 0xff61d395
    else
      i32.const 0xff4584db
    end
    call $rect
    global.get $world_present
    if
      i32.const 12
      i32.const 45
      i32.const 108
      i32.const 48
      i32.const 0xffe6bc57
      call $rect
    end)

  (func (export "render") (param i32 i32 i32)
    call $box)

  (func (export "render_menu") (param i32 i32 i32)
    call $box)

  (func (export "click") (param $x i32) (param $y i32) (param $button i32)
    local.get $button
    i32.eqz
    local.get $x
    i32.const 12
    i32.ge_s
    i32.and
    local.get $x
    i32.const 108
    i32.lt_s
    i32.and
    local.get $y
    i32.const 12
    i32.ge_s
    i32.and
    local.get $y
    i32.const 42
    i32.lt_s
    i32.and
    if
      global.get $selected
      i32.eqz
      global.set $selected
    end))
