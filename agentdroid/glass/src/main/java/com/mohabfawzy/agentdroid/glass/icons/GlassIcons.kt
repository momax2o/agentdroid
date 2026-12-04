package com.mohabfawzy.agentdroid.glass.icons

import androidx.annotation.DrawableRes
import com.mohabfawzy.agentdroid.glass.R

/**
 * The 42 Glass line icons, converted from the mockup's SVG sprite (round2.html).
 * Every icon is a 24dp, white, 1.7 stroke vector; tint at the use site.
 * Names follow the sprite ids without the `i-` prefix, except i-wa (WhatsApp)
 * and i-pinI (Pushpin, to keep it apart from Pin).
 */
object GlassIcons {
    @DrawableRes val Phone = R.drawable.glass_ic_phone
    @DrawableRes val Msg = R.drawable.glass_ic_msg
    @DrawableRes val Camera = R.drawable.glass_ic_camera
    @DrawableRes val Globe = R.drawable.glass_ic_globe
    @DrawableRes val Search = R.drawable.glass_ic_search
    @DrawableRes val Mic = R.drawable.glass_ic_mic
    @DrawableRes val File = R.drawable.glass_ic_file
    @DrawableRes val User = R.drawable.glass_ic_user
    @DrawableRes val Spark = R.drawable.glass_ic_spark
    @DrawableRes val Up = R.drawable.glass_ic_up
    @DrawableRes val Cal = R.drawable.glass_ic_cal
    @DrawableRes val Gear = R.drawable.glass_ic_gear
    @DrawableRes val Folder = R.drawable.glass_ic_folder
    @DrawableRes val Mail = R.drawable.glass_ic_mail
    @DrawableRes val Pin = R.drawable.glass_ic_pin
    @DrawableRes val Music = R.drawable.glass_ic_music
    @DrawableRes val Image = R.drawable.glass_ic_image
    @DrawableRes val Clock = R.drawable.glass_ic_clock
    @DrawableRes val Note = R.drawable.glass_ic_note
    @DrawableRes val Wallet = R.drawable.glass_ic_wallet
    @DrawableRes val Sun = R.drawable.glass_ic_sun
    @DrawableRes val Bag = R.drawable.glass_ic_bag
    @DrawableRes val Grid = R.drawable.glass_ic_grid
    @DrawableRes val Bot = R.drawable.glass_ic_bot
    @DrawableRes val Arrow = R.drawable.glass_ic_arrow
    @DrawableRes val Lock = R.drawable.glass_ic_lock
    @DrawableRes val Calc = R.drawable.glass_ic_calc
    @DrawableRes val WhatsApp = R.drawable.glass_ic_whatsapp
    @DrawableRes val Sms = R.drawable.glass_ic_sms
    @DrawableRes val Check = R.drawable.glass_ic_check
    @DrawableRes val Stop = R.drawable.glass_ic_stop
    @DrawableRes val Undo = R.drawable.glass_ic_undo
    @DrawableRes val Chev = R.drawable.glass_ic_chev
    @DrawableRes val Pc = R.drawable.glass_ic_pc
    @DrawableRes val Alert = R.drawable.glass_ic_alert
    @DrawableRes val Pushpin = R.drawable.glass_ic_pushpin
    @DrawableRes val Power = R.drawable.glass_ic_power
    @DrawableRes val Hand = R.drawable.glass_ic_hand
    @DrawableRes val Fold = R.drawable.glass_ic_fold
    @DrawableRes val Palette = R.drawable.glass_ic_palette
    @DrawableRes val Backup = R.drawable.glass_ic_backup
    @DrawableRes val Gesture = R.drawable.glass_ic_gesture

    // Plan 3 (F15): four icons the sprite lacks, drawn in its own stroke style.
    @DrawableRes val More = R.drawable.glass_ic_more
    @DrawableRes val Close = R.drawable.glass_ic_close
    @DrawableRes val Plus = R.drawable.glass_ic_plus
    @DrawableRes val Minus = R.drawable.glass_ic_minus

    /** Send has no icon of its own: it is the sprite's Arrow. */
    @DrawableRes val Send = Arrow

    /** Every mockup sprite icon, keyed by its original sprite id. */
    val all: Map<String, Int> = linkedMapOf(
        "i-phone" to Phone,
        "i-msg" to Msg,
        "i-camera" to Camera,
        "i-globe" to Globe,
        "i-search" to Search,
        "i-mic" to Mic,
        "i-file" to File,
        "i-user" to User,
        "i-spark" to Spark,
        "i-up" to Up,
        "i-cal" to Cal,
        "i-gear" to Gear,
        "i-folder" to Folder,
        "i-mail" to Mail,
        "i-pin" to Pin,
        "i-music" to Music,
        "i-image" to Image,
        "i-clock" to Clock,
        "i-note" to Note,
        "i-wallet" to Wallet,
        "i-sun" to Sun,
        "i-bag" to Bag,
        "i-grid" to Grid,
        "i-bot" to Bot,
        "i-arrow" to Arrow,
        "i-lock" to Lock,
        "i-calc" to Calc,
        "i-wa" to WhatsApp,
        "i-sms" to Sms,
        "i-check" to Check,
        "i-stop" to Stop,
        "i-undo" to Undo,
        "i-chev" to Chev,
        "i-pc" to Pc,
        "i-alert" to Alert,
        "i-pinI" to Pushpin,
        "i-power" to Power,
        "i-hand" to Hand,
        "i-fold" to Fold,
        "i-palette" to Palette,
        "i-backup" to Backup,
        "i-gesture" to Gesture,
    )

    /** The icons added beside the sprite (F15), keyed by name. */
    val added: Map<String, Int> = linkedMapOf(
        "more" to More,
        "close" to Close,
        "plus" to Plus,
        "minus" to Minus,
    )
}
