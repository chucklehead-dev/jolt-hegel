// Generated from resources/hegel/abi.edn. DO NOT EDIT.
#pragma once

#include <cstddef>
#include <cstdint>
#include <cstdlib>
#include <cstring>
#include <stdexcept>
#include <string>
#include <type_traits>
#include <jank/runtime/convert.hpp>
#include <jank/runtime/rtti.hpp>
#include <jank/runtime/obj/big_integer.hpp>
#include <jank/runtime/obj/persistent_string.hpp>
#if defined(_WIN32)
#include <windows.h>
#else
#include <dlfcn.h>
#endif

extern "C"
{
struct hegel_jank_hegel_collection;
struct hegel_jank_hegel_context;
struct hegel_jank_hegel_date_options;
struct hegel_jank_hegel_failure;
struct hegel_jank_hegel_grammar;
struct hegel_jank_hegel_grammar_builder;
struct hegel_jank_hegel_grammar_draw;
struct hegel_jank_hegel_pool;
struct hegel_jank_hegel_printer;
struct hegel_jank_hegel_printer_options;
struct hegel_jank_hegel_recursion;
struct hegel_jank_hegel_reflow_options;
struct hegel_jank_hegel_repeat;
struct hegel_jank_hegel_run;
struct hegel_jank_hegel_run_result;
struct hegel_jank_hegel_settings;
struct hegel_jank_hegel_span_spec;
struct hegel_jank_hegel_state_machine;
struct hegel_jank_hegel_string_generator;
struct hegel_jank_hegel_test_case;
struct hegel_jank_hegel_timezone_spec;
struct hegel_jank_hegel_zone_source;
struct hegel_jank_hegel_zoned_spec;
struct hegel_jank_hegel_bytes_result;
struct hegel_jank_hegel_date;
struct hegel_jank_hegel_duration;
struct hegel_jank_hegel_offset;
struct hegel_jank_hegel_printer_value_result;
struct hegel_jank_hegel_span;
struct hegel_jank_hegel_string;
struct hegel_jank_hegel_time;
struct hegel_jank_hegel_timestamp;
struct hegel_jank_hegel_zone_oracle;
struct hegel_jank_hegel_zone_rule_date;
struct hegel_jank_hegel_datetime;
struct hegel_jank_hegel_timezone_info;
struct hegel_jank_hegel_timezone_offset;
struct hegel_jank_hegel_timezone_resolution;
struct hegel_jank_hegel_zone_type;
struct hegel_jank_hegel_zone_data;
struct hegel_jank_hegel_zone_transition;
struct hegel_jank_hegel_zoned_datetime;

using hegel_jank_hegel_observability_callback = void (*) (void *, hegel_jank_hegel_string, std::uint64_t);
using hegel_jank_hegel_observability_release = void (*) (void *);
using hegel_jank_hegel_output_callback = void (*) (void *, char const *, std::size_t);
using hegel_jank_hegel_zone_loader = std::int32_t (*) (void *, hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string);
using hegel_jank_hegel_zone_loader_release = void (*) (void *);
using hegel_jank_hegel_zone_next_transition_fn = std::int32_t (*) (void *, hegel_jank_hegel_context *, std::int64_t, std::uint8_t *, std::int64_t *);
using hegel_jank_hegel_zone_offset_fn = std::int32_t (*) (void *, hegel_jank_hegel_context *, std::int64_t, hegel_jank_hegel_zone_type *);

struct hegel_jank_hegel_bytes_result
{
  std::uint8_t * data;
  std::size_t len;
};

struct hegel_jank_hegel_date
{
  std::int32_t year;
  std::uint8_t month;
  std::uint8_t day;
};

struct hegel_jank_hegel_duration
{
  std::int64_t seconds;
  std::int32_t nanoseconds;
};

struct hegel_jank_hegel_offset
{
  std::int32_t seconds;
  std::uint8_t known;
};

struct hegel_jank_hegel_printer_value_result
{
  std::int8_t * data;
  std::size_t len;
};

struct hegel_jank_hegel_span
{
  std::int64_t years;
  std::int64_t months;
  std::int64_t weeks;
  std::int64_t days;
  std::int64_t hours;
  std::int64_t minutes;
  std::int64_t seconds;
  std::int64_t milliseconds;
  std::int64_t microseconds;
  std::int64_t nanoseconds;
};

struct hegel_jank_hegel_string
{
  char const * data;
  std::size_t len;
};

struct hegel_jank_hegel_time
{
  std::uint8_t hour;
  std::uint8_t minute;
  std::uint8_t second;
  std::uint32_t nanosecond;
};

struct hegel_jank_hegel_timestamp
{
  std::int64_t second;
  std::uint32_t nanosecond;
};

struct hegel_jank_hegel_zone_oracle
{
  hegel_jank_hegel_zone_offset_fn offset_at;
  hegel_jank_hegel_zone_next_transition_fn next_transition;
  void * user_data;
  std::int32_t first_year;
  std::int32_t last_year;
  std::uint32_t after;
};

struct hegel_jank_hegel_zone_rule_date
{
  std::uint32_t kind;
  std::uint16_t day;
  std::uint8_t month;
  std::uint8_t week;
  std::uint8_t weekday;
  std::int32_t time;
};

struct hegel_jank_hegel_datetime
{
  hegel_jank_hegel_date date;
  hegel_jank_hegel_time time;
};

struct hegel_jank_hegel_timezone_info
{
  std::uint8_t known;
  hegel_jank_hegel_string primary_name;
  std::uint8_t is_link;
  std::uint16_t rank;
  std::uint32_t tags;
};

struct hegel_jank_hegel_timezone_offset
{
  std::int32_t offset_seconds;
  std::uint8_t offset_known;
  std::uint8_t is_dst;
  hegel_jank_hegel_string abbreviation;
};

struct hegel_jank_hegel_timezone_resolution
{
  std::int32_t kind;
  std::int32_t offset_before;
  std::int32_t offset_after;
  std::int32_t offset_seconds;
  std::uint8_t offset_known;
  hegel_jank_hegel_timestamp timestamp;
};

struct hegel_jank_hegel_zone_type
{
  std::int32_t utoff;
  std::uint8_t is_dst;
  hegel_jank_hegel_string abbreviation;
};

struct hegel_jank_hegel_zone_data
{
  hegel_jank_hegel_zone_type initial;
  hegel_jank_hegel_zone_transition * transitions;
  std::size_t transition_count;
  std::uint32_t after;
  hegel_jank_hegel_zone_type standard;
  std::uint8_t has_dst;
  hegel_jank_hegel_zone_type dst;
  hegel_jank_hegel_zone_rule_date dst_start;
  hegel_jank_hegel_zone_rule_date dst_end;
  std::int32_t last_year;
};

struct hegel_jank_hegel_zone_transition
{
  std::int64_t instant;
  hegel_jank_hegel_zone_type local_type;
};

struct hegel_jank_hegel_zoned_datetime
{
  hegel_jank_hegel_datetime civil;
  std::int32_t offset_seconds;
  std::uint8_t offset_known;
  std::uint8_t fold;
  std::int32_t kind;
  std::int32_t offset_before;
  std::int32_t offset_after;
  hegel_jank_hegel_timestamp timestamp;
};

using hegel_jank_fn_add_observability_callback = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_observability_callback, void *, std::uint8_t, hegel_jank_hegel_observability_release); // hegel_add_observability_callback
using hegel_jank_fn_antithesis_setup_complete = std::int32_t (*) (hegel_jank_hegel_context *); // hegel_antithesis_setup_complete
using hegel_jank_fn_collection_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_collection *); // hegel_collection_free
using hegel_jank_fn_collection_more = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_collection *, std::uint8_t *); // hegel_collection_more
using hegel_jank_fn_collection_reject = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_collection *, hegel_jank_hegel_string *); // hegel_collection_reject
using hegel_jank_fn_context_free = std::int32_t (*) (hegel_jank_hegel_context *); // hegel_context_free
using hegel_jank_fn_context_last_error = hegel_jank_hegel_string (*) (hegel_jank_hegel_context *); // hegel_context_last_error
using hegel_jank_fn_context_new = hegel_jank_hegel_context * (*) (void); // hegel_context_new
using hegel_jank_fn_context_set_error = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string); // hegel_context_set_error
using hegel_jank_fn_date_options_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_date_options *); // hegel_date_options_free
using hegel_jank_fn_date_options_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_date_options * *); // hegel_date_options_new
using hegel_jank_fn_date_options_set_months = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_date_options *, std::uint32_t); // hegel_date_options_set_months
using hegel_jank_fn_date_options_set_weekdays = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_date_options *, std::uint32_t); // hegel_date_options_set_weekdays
using hegel_jank_fn_event = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_string); // hegel_event
using hegel_jank_fn_event_value = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, double, hegel_jank_hegel_string); // hegel_event_value
using hegel_jank_fn_failure_caveat = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_failure *, hegel_jank_hegel_string * *); // hegel_failure_caveat
using hegel_jank_fn_failure_diagnostic = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_failure *, hegel_jank_hegel_string * *); // hegel_failure_diagnostic
using hegel_jank_fn_failure_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_failure *); // hegel_failure_free
using hegel_jank_fn_failure_origin = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_failure *, hegel_jank_hegel_string *); // hegel_failure_origin
using hegel_jank_fn_failure_output = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_failure *, hegel_jank_hegel_string * *); // hegel_failure_output
using hegel_jank_fn_failure_reproduction_blob = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_failure *, hegel_jank_hegel_string * *); // hegel_failure_reproduction_blob
using hegel_jank_fn_format_date = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_date, hegel_jank_hegel_string *); // hegel_format_date
using hegel_jank_fn_format_datetime = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_datetime, hegel_jank_hegel_string *); // hegel_format_datetime
using hegel_jank_fn_format_duration = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_duration, hegel_jank_hegel_string *); // hegel_format_duration
using hegel_jank_fn_format_offset = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_offset, hegel_jank_hegel_string *); // hegel_format_offset
using hegel_jank_fn_format_span = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_span *, hegel_jank_hegel_string *); // hegel_format_span
using hegel_jank_fn_format_time = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_time, hegel_jank_hegel_string *); // hegel_format_time
using hegel_jank_fn_format_timestamp = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_timestamp, hegel_jank_hegel_string *); // hegel_format_timestamp
using hegel_jank_fn_format_zoned_datetime = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zoned_datetime *, hegel_jank_hegel_string, hegel_jank_hegel_string *); // hegel_format_zoned_datetime
using hegel_jank_fn_generate_boolean = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, double, std::uint8_t, std::uint8_t, std::uint8_t *); // hegel_generate_boolean
using hegel_jank_fn_generate_bytes = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint64_t, std::uint64_t, hegel_jank_hegel_bytes_result *); // hegel_generate_bytes
using hegel_jank_fn_generate_bytes_result_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_bytes_result *); // hegel_generate_bytes_result_free
using hegel_jank_fn_generate_date = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_date, hegel_jank_hegel_date, hegel_jank_hegel_date_options *, hegel_jank_hegel_date *); // hegel_generate_date
using hegel_jank_fn_generate_datetime = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_datetime, hegel_jank_hegel_datetime, std::uint32_t, hegel_jank_hegel_datetime *); // hegel_generate_datetime
using hegel_jank_fn_generate_duration = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_duration, hegel_jank_hegel_duration, std::uint32_t, hegel_jank_hegel_duration *); // hegel_generate_duration
using hegel_jank_fn_generate_float = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint32_t, double, double, std::uint8_t, std::uint8_t, std::uint8_t, std::uint8_t, double, double *); // hegel_generate_float
using hegel_jank_fn_generate_grammar = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_grammar *, std::uint64_t, hegel_jank_hegel_string *); // hegel_generate_grammar
using hegel_jank_fn_generate_integer = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::int64_t, std::int64_t, std::int64_t *); // hegel_generate_integer
using hegel_jank_fn_generate_integer_big = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint8_t *, std::size_t, std::uint8_t *, std::size_t, std::uint8_t *, std::size_t, std::size_t *); // hegel_generate_integer_big
using hegel_jank_fn_generate_ipv4 = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint8_t *); // hegel_generate_ipv4
using hegel_jank_fn_generate_ipv6 = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint8_t *); // hegel_generate_ipv6
using hegel_jank_fn_generate_offset = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::int32_t, std::int32_t, std::uint32_t, std::uint8_t, hegel_jank_hegel_offset *); // hegel_generate_offset
using hegel_jank_fn_generate_span = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_span_spec *, hegel_jank_hegel_span *); // hegel_generate_span
using hegel_jank_fn_generate_string = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_string_generator *, hegel_jank_hegel_string *); // hegel_generate_string
using hegel_jank_fn_generate_time = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_time, hegel_jank_hegel_time, std::uint32_t, hegel_jank_hegel_time *); // hegel_generate_time
using hegel_jank_fn_generate_timestamp = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_timestamp, hegel_jank_hegel_timestamp, std::uint32_t, hegel_jank_hegel_timestamp *); // hegel_generate_timestamp
using hegel_jank_fn_generate_timezone = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_timezone_spec *, hegel_jank_hegel_string *); // hegel_generate_timezone
using hegel_jank_fn_generate_uuid = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint8_t, std::uint8_t, std::uint8_t *); // hegel_generate_uuid
using hegel_jank_fn_generate_zoned_datetime = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_timezone_spec *, hegel_jank_hegel_zoned_spec *, hegel_jank_hegel_zoned_datetime *, hegel_jank_hegel_string *); // hegel_generate_zoned_datetime
using hegel_jank_fn_generate_zoned_datetime_for_zone = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string, hegel_jank_hegel_zoned_spec *, hegel_jank_hegel_zoned_datetime *); // hegel_generate_zoned_datetime_for_zone
using hegel_jank_fn_grammar_builder_file = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_grammar_builder *, std::size_t, hegel_jank_hegel_string *); // hegel_grammar_builder_file
using hegel_jank_fn_grammar_builder_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_grammar_builder *); // hegel_grammar_builder_free
using hegel_jank_fn_grammar_builder_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string, hegel_jank_hegel_grammar_builder * *); // hegel_grammar_builder_new
using hegel_jank_fn_grammar_builder_provide = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_grammar_builder *, std::size_t, hegel_jank_hegel_string *); // hegel_grammar_builder_provide
using hegel_jank_fn_grammar_draw_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_grammar_draw *); // hegel_grammar_draw_free
using hegel_jank_fn_grammar_draw_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_grammar *, std::uint64_t, hegel_jank_hegel_grammar_draw * *); // hegel_grammar_draw_new
using hegel_jank_fn_grammar_draw_next = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_grammar_draw *, std::size_t *); // hegel_grammar_draw_next
using hegel_jank_fn_grammar_draw_provide = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_grammar_draw *, hegel_jank_hegel_string); // hegel_grammar_draw_provide
using hegel_jank_fn_grammar_draw_result = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_grammar_draw *, hegel_jank_hegel_string *); // hegel_grammar_draw_result
using hegel_jank_fn_grammar_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_grammar *); // hegel_grammar_free
using hegel_jank_fn_grammar_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_grammar_builder *, hegel_jank_hegel_string *, std::uint64_t, std::uint32_t, hegel_jank_hegel_string_generator *, hegel_jank_hegel_string *, std::size_t, hegel_jank_hegel_grammar * *); // hegel_grammar_new
using hegel_jank_fn_grammar_placeholder = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_grammar *, hegel_jank_hegel_string, hegel_jank_hegel_string *); // hegel_grammar_placeholder
using hegel_jank_fn_label_combine = std::int32_t (*) (hegel_jank_hegel_context *, std::uint64_t *, std::size_t, std::uint64_t *); // hegel_label_combine
using hegel_jank_fn_label_from_name = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string, std::uint64_t *); // hegel_label_from_name
using hegel_jank_fn_mark_complete = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint32_t, hegel_jank_hegel_string *, hegel_jank_hegel_string *, hegel_jank_hegel_string *); // hegel_mark_complete
using hegel_jank_fn_new_collection = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint64_t, std::uint64_t, hegel_jank_hegel_collection * *); // hegel_new_collection
using hegel_jank_fn_new_pool = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_pool * *); // hegel_new_pool
using hegel_jank_fn_new_recursion = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint64_t, std::uint64_t, hegel_jank_hegel_recursion * *); // hegel_new_recursion
using hegel_jank_fn_new_repeat = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_repeat * *); // hegel_new_repeat
using hegel_jank_fn_new_state_machine = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::int64_t, std::int64_t, std::int64_t, hegel_jank_hegel_state_machine * *); // hegel_new_state_machine
using hegel_jank_fn_next_test_case = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_run *, hegel_jank_hegel_test_case * *); // hegel_next_test_case
using hegel_jank_fn_note = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_string); // hegel_note
using hegel_jank_fn_output_stderr = void (*) (void *, char const *, std::size_t); // hegel_output_stderr
using hegel_jank_fn_output_stderr_callback = hegel_jank_hegel_output_callback (*) (void); // hegel_output_stderr_callback
using hegel_jank_fn_owned_string_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string *); // hegel_owned_string_free
using hegel_jank_fn_pause_faults = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *); // hegel_pause_faults
using hegel_jank_fn_pool_add = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_pool *, std::int64_t *); // hegel_pool_add
using hegel_jank_fn_pool_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_pool *); // hegel_pool_free
using hegel_jank_fn_pool_generate = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_pool *, std::uint8_t, std::int64_t *); // hegel_pool_generate
using hegel_jank_fn_pool_restore = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_pool *, std::int64_t); // hegel_pool_restore
using hegel_jank_fn_printer_abort_speculative = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *); // hegel_printer_abort_speculative
using hegel_jank_fn_printer_begin_group = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *, std::uint64_t, hegel_jank_hegel_string); // hegel_printer_begin_group
using hegel_jank_fn_printer_begin_speculative = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *); // hegel_printer_begin_speculative
using hegel_jank_fn_printer_breakable = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *, hegel_jank_hegel_string); // hegel_printer_breakable
using hegel_jank_fn_printer_comment = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *, hegel_jank_hegel_string); // hegel_printer_comment
using hegel_jank_fn_printer_commit_speculative = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *); // hegel_printer_commit_speculative
using hegel_jank_fn_printer_deferred = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *, hegel_jank_hegel_printer * *); // hegel_printer_deferred
using hegel_jank_fn_printer_end_group = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *, hegel_jank_hegel_string); // hegel_printer_end_group
using hegel_jank_fn_printer_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *); // hegel_printer_free
using hegel_jank_fn_printer_hard_break = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *); // hegel_printer_hard_break
using hegel_jank_fn_printer_if_break = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *, hegel_jank_hegel_string); // hegel_printer_if_break
using hegel_jank_fn_printer_is_live = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *, std::uint8_t *); // hegel_printer_is_live
using hegel_jank_fn_printer_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer_options *, hegel_jank_hegel_printer * *); // hegel_printer_new
using hegel_jank_fn_printer_options_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer_options *); // hegel_printer_options_free
using hegel_jank_fn_printer_options_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer_options * *); // hegel_printer_options_new
using hegel_jank_fn_printer_options_set_max_width = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer_options *, std::uint64_t); // hegel_printer_options_set_max_width
using hegel_jank_fn_printer_reflow = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *, hegel_jank_hegel_reflow_options *, hegel_jank_hegel_string); // hegel_printer_reflow
using hegel_jank_fn_printer_resolve = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *); // hegel_printer_resolve
using hegel_jank_fn_printer_shift_indent = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *, std::int64_t); // hegel_printer_shift_indent
using hegel_jank_fn_printer_text = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *, hegel_jank_hegel_string); // hegel_printer_text
using hegel_jank_fn_printer_value = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer *, hegel_jank_hegel_printer_value_result *); // hegel_printer_value
using hegel_jank_fn_printer_value_result_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_printer_value_result *); // hegel_printer_value_result_free
using hegel_jank_fn_recursion_branch = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_recursion *, std::uint64_t, std::uint8_t *); // hegel_recursion_branch
using hegel_jank_fn_recursion_finish = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_recursion *); // hegel_recursion_finish
using hegel_jank_fn_recursion_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_recursion *); // hegel_recursion_free
using hegel_jank_fn_recursion_leaf = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_recursion *); // hegel_recursion_leaf
using hegel_jank_fn_recursion_retry = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_recursion *); // hegel_recursion_retry
using hegel_jank_fn_reflow_options_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_reflow_options *); // hegel_reflow_options_free
using hegel_jank_fn_reflow_options_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_reflow_options * *); // hegel_reflow_options_new
using hegel_jank_fn_remove_observability_callback = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_observability_callback, void *); // hegel_remove_observability_callback
using hegel_jank_fn_repeat_failed = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_repeat *); // hegel_repeat_failed
using hegel_jank_fn_repeat_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_repeat *); // hegel_repeat_free
using hegel_jank_fn_repeat_more = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_repeat *, std::uint8_t *); // hegel_repeat_more
using hegel_jank_fn_run_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_run *); // hegel_run_free
using hegel_jank_fn_run_result = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_run *, hegel_jank_hegel_run_result * *); // hegel_run_result
using hegel_jank_fn_run_result_error = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_run_result *, hegel_jank_hegel_string * *); // hegel_run_result_error
using hegel_jank_fn_run_result_error_kind = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_run_result *, std::int32_t *, std::uint32_t *); // hegel_run_result_error_kind
using hegel_jank_fn_run_result_failure = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_run_result *, std::size_t, hegel_jank_hegel_failure * *); // hegel_run_result_failure
using hegel_jank_fn_run_result_failure_count = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_run_result *, std::size_t *); // hegel_run_result_failure_count
using hegel_jank_fn_run_result_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_run_result *); // hegel_run_result_free
using hegel_jank_fn_run_result_status = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_run_result *, std::int32_t *); // hegel_run_result_status
using hegel_jank_fn_run_set_observability_callback = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_run *, hegel_jank_hegel_output_callback, void *); // hegel_run_set_observability_callback
using hegel_jank_fn_run_start = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, hegel_jank_hegel_output_callback, void *, hegel_jank_hegel_run * *); // hegel_run_start
using hegel_jank_fn_run_start_blob = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, hegel_jank_hegel_string, hegel_jank_hegel_output_callback, void *, hegel_jank_hegel_run * *); // hegel_run_start_blob
using hegel_jank_fn_set_default_profile = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string); // hegel_set_default_profile
using hegel_jank_fn_set_default_zone_source = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *); // hegel_set_default_zone_source
using hegel_jank_fn_set_unicode_version = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string); // hegel_set_unicode_version
using hegel_jank_fn_settings_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *); // hegel_settings_free
using hegel_jank_fn_settings_get_backend = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::int32_t *); // hegel_settings_get_backend
using hegel_jank_fn_settings_get_database = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, hegel_jank_hegel_string * *); // hegel_settings_get_database
using hegel_jank_fn_settings_get_derandomize = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t *); // hegel_settings_get_derandomize
using hegel_jank_fn_settings_get_nondeterminism_strictness = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::int32_t *); // hegel_settings_get_nondeterminism_strictness
using hegel_jank_fn_settings_get_observability = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, hegel_jank_hegel_string * *); // hegel_settings_get_observability
using hegel_jank_fn_settings_get_observability_phases = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint32_t *); // hegel_settings_get_observability_phases
using hegel_jank_fn_settings_get_phases = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint32_t *); // hegel_settings_get_phases
using hegel_jank_fn_settings_get_print_blob = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t *); // hegel_settings_get_print_blob
using hegel_jank_fn_settings_get_report_multiple_failures = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t *); // hegel_settings_get_report_multiple_failures
using hegel_jank_fn_settings_get_seed = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint64_t *, std::uint8_t *); // hegel_settings_get_seed
using hegel_jank_fn_settings_get_show_statistics = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t *); // hegel_settings_get_show_statistics
using hegel_jank_fn_settings_get_stop_on_first_failure = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t *); // hegel_settings_get_stop_on_first_failure
using hegel_jank_fn_settings_get_suppress_health_check = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint32_t *); // hegel_settings_get_suppress_health_check
using hegel_jank_fn_settings_get_test_cases = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint64_t *); // hegel_settings_get_test_cases
using hegel_jank_fn_settings_get_unbounded_choices = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t *); // hegel_settings_get_unbounded_choices
using hegel_jank_fn_settings_get_verbosity = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::int32_t *); // hegel_settings_get_verbosity
using hegel_jank_fn_settings_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings * *); // hegel_settings_new
using hegel_jank_fn_settings_new_for_profile = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string, hegel_jank_hegel_settings * *); // hegel_settings_new_for_profile
using hegel_jank_fn_settings_register_profile = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string, hegel_jank_hegel_settings *); // hegel_settings_register_profile
using hegel_jank_fn_settings_set_backend = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint32_t); // hegel_settings_set_backend
using hegel_jank_fn_settings_set_database = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, hegel_jank_hegel_string *); // hegel_settings_set_database
using hegel_jank_fn_settings_set_database_key = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, hegel_jank_hegel_string *); // hegel_settings_set_database_key
using hegel_jank_fn_settings_set_derandomize = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t); // hegel_settings_set_derandomize
using hegel_jank_fn_settings_set_from_string = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, hegel_jank_hegel_string, hegel_jank_hegel_string); // hegel_settings_set_from_string
using hegel_jank_fn_settings_set_nondeterminism_strictness = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint32_t); // hegel_settings_set_nondeterminism_strictness
using hegel_jank_fn_settings_set_observability = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, hegel_jank_hegel_string *); // hegel_settings_set_observability
using hegel_jank_fn_settings_set_observability_phases = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint32_t); // hegel_settings_set_observability_phases
using hegel_jank_fn_settings_set_phases = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint32_t); // hegel_settings_set_phases
using hegel_jank_fn_settings_set_print_blob = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t); // hegel_settings_set_print_blob
using hegel_jank_fn_settings_set_report_multiple_failures = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t); // hegel_settings_set_report_multiple_failures
using hegel_jank_fn_settings_set_seed = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint64_t, std::uint8_t); // hegel_settings_set_seed
using hegel_jank_fn_settings_set_show_statistics = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t); // hegel_settings_set_show_statistics
using hegel_jank_fn_settings_set_stop_on_first_failure = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t); // hegel_settings_set_stop_on_first_failure
using hegel_jank_fn_settings_set_suppress_health_check = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint32_t); // hegel_settings_set_suppress_health_check
using hegel_jank_fn_settings_set_test_cases = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint64_t); // hegel_settings_set_test_cases
using hegel_jank_fn_settings_set_test_location = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, hegel_jank_hegel_string, std::uint32_t, hegel_jank_hegel_string, hegel_jank_hegel_string); // hegel_settings_set_test_location
using hegel_jank_fn_settings_set_unbounded_choices = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint8_t); // hegel_settings_set_unbounded_choices
using hegel_jank_fn_settings_set_verbosity = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, std::uint32_t); // hegel_settings_set_verbosity
using hegel_jank_fn_span_spec_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_span_spec *); // hegel_span_spec_free
using hegel_jank_fn_span_spec_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_span_spec * *); // hegel_span_spec_new
using hegel_jank_fn_span_spec_set_sign = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_span_spec *, std::uint32_t); // hegel_span_spec_set_sign
using hegel_jank_fn_span_spec_set_unit_bounds = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_span_spec *, std::uint32_t, std::int64_t, std::int64_t); // hegel_span_spec_set_unit_bounds
using hegel_jank_fn_span_spec_validate = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_span_spec *); // hegel_span_spec_validate
using hegel_jank_fn_start_span = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint64_t); // hegel_start_span
using hegel_jank_fn_state_machine_add_invariant = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_state_machine *, hegel_jank_hegel_string, std::uint8_t); // hegel_state_machine_add_invariant
using hegel_jank_fn_state_machine_add_rule = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_state_machine *, hegel_jank_hegel_string, double, std::int64_t *, std::size_t); // hegel_state_machine_add_rule
using hegel_jank_fn_state_machine_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_state_machine *); // hegel_state_machine_free
using hegel_jank_fn_state_machine_next_group = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_state_machine *, std::int64_t *, std::int64_t *); // hegel_state_machine_next_group
using hegel_jank_fn_state_machine_next_rule = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_state_machine *, std::int64_t, std::int64_t *); // hegel_state_machine_next_rule
using hegel_jank_fn_state_machine_rule_rejected = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_state_machine *, std::int64_t); // hegel_state_machine_rule_rejected
using hegel_jank_fn_state_machine_should_check_invariant = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_state_machine *, std::int64_t, std::uint8_t *); // hegel_state_machine_should_check_invariant
using hegel_jank_fn_state_machine_start = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_state_machine *, std::int64_t *); // hegel_state_machine_start
using hegel_jank_fn_stop_span = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint8_t); // hegel_stop_span
using hegel_jank_fn_string_generator_domain = std::int32_t (*) (hegel_jank_hegel_context *, std::uint64_t, hegel_jank_hegel_string_generator * *); // hegel_string_generator_domain
using hegel_jank_fn_string_generator_email = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string_generator * *); // hegel_string_generator_email
using hegel_jank_fn_string_generator_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string_generator *); // hegel_string_generator_free
using hegel_jank_fn_string_generator_regex = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string, std::uint8_t, hegel_jank_hegel_string_generator *, hegel_jank_hegel_string_generator * *); // hegel_string_generator_regex
using hegel_jank_fn_string_generator_text = std::int32_t (*) (hegel_jank_hegel_context *, std::uint64_t, std::uint64_t, hegel_jank_hegel_string *, std::uint32_t, std::uint32_t, hegel_jank_hegel_string *, std::size_t, hegel_jank_hegel_string *, std::size_t, hegel_jank_hegel_string, hegel_jank_hegel_string, hegel_jank_hegel_string_generator * *); // hegel_string_generator_text
using hegel_jank_fn_string_generator_url = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string_generator * *); // hegel_string_generator_url
using hegel_jank_fn_target = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, double, hegel_jank_hegel_string); // hegel_target
using hegel_jank_fn_test_case_block = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint64_t, hegel_jank_hegel_test_case * *); // hegel_test_case_block
using hegel_jank_fn_test_case_clone = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_test_case * *); // hegel_test_case_clone
using hegel_jank_fn_test_case_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *); // hegel_test_case_free
using hegel_jank_fn_test_case_from_blob = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_settings *, hegel_jank_hegel_string, hegel_jank_hegel_output_callback, void *, hegel_jank_hegel_test_case * *); // hegel_test_case_from_blob
using hegel_jank_fn_test_case_printer = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_printer_options *, hegel_jank_hegel_printer * *); // hegel_test_case_printer
using hegel_jank_fn_test_case_set_observation_data = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_string); // hegel_test_case_set_observation_data
using hegel_jank_fn_test_case_set_observation_metadata = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, hegel_jank_hegel_string); // hegel_test_case_set_observation_metadata
using hegel_jank_fn_test_case_set_worker = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::int64_t); // hegel_test_case_set_worker
using hegel_jank_fn_test_case_wants_detail = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint8_t *); // hegel_test_case_wants_detail
using hegel_jank_fn_test_case_wants_observation = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint8_t *); // hegel_test_case_wants_observation
using hegel_jank_fn_test_case_wants_output = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *, std::uint8_t *); // hegel_test_case_wants_output
using hegel_jank_fn_timezone_info = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string, hegel_jank_hegel_timezone_info *); // hegel_timezone_info
using hegel_jank_fn_timezone_info_in = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string, hegel_jank_hegel_timezone_info *); // hegel_timezone_info_in
using hegel_jank_fn_timezone_offset_at = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string, hegel_jank_hegel_timestamp, hegel_jank_hegel_timezone_offset *); // hegel_timezone_offset_at
using hegel_jank_fn_timezone_offset_at_in = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string, hegel_jank_hegel_timestamp, hegel_jank_hegel_timezone_offset *); // hegel_timezone_offset_at_in
using hegel_jank_fn_timezone_resolve = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string, hegel_jank_hegel_datetime, hegel_jank_hegel_timezone_resolution *); // hegel_timezone_resolve
using hegel_jank_fn_timezone_resolve_in = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string, hegel_jank_hegel_datetime, hegel_jank_hegel_timezone_resolution *); // hegel_timezone_resolve_in
using hegel_jank_fn_timezone_spec_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_timezone_spec *); // hegel_timezone_spec_free
using hegel_jank_fn_timezone_spec_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_timezone_spec * *); // hegel_timezone_spec_new
using hegel_jank_fn_timezone_spec_set_legacy = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_timezone_spec *, std::uint8_t); // hegel_timezone_spec_set_legacy
using hegel_jank_fn_timezone_spec_set_links = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_timezone_spec *, std::uint8_t); // hegel_timezone_spec_set_links
using hegel_jank_fn_timezone_spec_set_names = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_timezone_spec *, hegel_jank_hegel_string *, std::size_t); // hegel_timezone_spec_set_names
using hegel_jank_fn_timezone_spec_set_opaque = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_timezone_spec *, std::uint8_t); // hegel_timezone_spec_set_opaque
using hegel_jank_fn_timezone_spec_set_source = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_timezone_spec *, hegel_jank_hegel_zone_source *); // hegel_timezone_spec_set_source
using hegel_jank_fn_timezone_spec_set_unknown = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_timezone_spec *, std::uint8_t); // hegel_timezone_spec_set_unknown
using hegel_jank_fn_timezone_spec_validate = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_timezone_spec *); // hegel_timezone_spec_validate
using hegel_jank_fn_tzdb_version = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string *); // hegel_tzdb_version
using hegel_jank_fn_unpause_faults = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_test_case *); // hegel_unpause_faults
using hegel_jank_fn_validate_date = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_date, hegel_jank_hegel_date, hegel_jank_hegel_date_options *); // hegel_validate_date
using hegel_jank_fn_validate_datetime = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_datetime, hegel_jank_hegel_datetime, std::uint32_t); // hegel_validate_datetime
using hegel_jank_fn_validate_duration = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_duration, hegel_jank_hegel_duration, std::uint32_t); // hegel_validate_duration
using hegel_jank_fn_validate_offset = std::int32_t (*) (hegel_jank_hegel_context *, std::int32_t, std::int32_t, std::uint32_t, std::uint8_t); // hegel_validate_offset
using hegel_jank_fn_validate_time = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_time, hegel_jank_hegel_time, std::uint32_t); // hegel_validate_time
using hegel_jank_fn_validate_timestamp = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_timestamp, hegel_jank_hegel_timestamp, std::uint32_t); // hegel_validate_timestamp
using hegel_jank_fn_version = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_string *); // hegel_version
using hegel_jank_fn_zone_source_add_link = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string, hegel_jank_hegel_string); // hegel_zone_source_add_link
using hegel_jank_fn_zone_source_add_oracle = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string, hegel_jank_hegel_zone_oracle *); // hegel_zone_source_add_oracle
using hegel_jank_fn_zone_source_add_tzif = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string, std::uint8_t *, std::size_t); // hegel_zone_source_add_tzif
using hegel_jank_fn_zone_source_add_zone = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string, hegel_jank_hegel_zone_data *); // hegel_zone_source_add_zone
using hegel_jank_fn_zone_source_bundled = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source * *); // hegel_zone_source_bundled
using hegel_jank_fn_zone_source_declare = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string *, std::size_t); // hegel_zone_source_declare
using hegel_jank_fn_zone_source_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *); // hegel_zone_source_free
using hegel_jank_fn_zone_source_name = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, std::size_t, hegel_jank_hegel_string *); // hegel_zone_source_name
using hegel_jank_fn_zone_source_name_count = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, std::size_t *); // hegel_zone_source_name_count
using hegel_jank_fn_zone_source_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source * *); // hegel_zone_source_new
using hegel_jank_fn_zone_source_set_loader = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_zone_loader, void *, hegel_jank_hegel_zone_loader_release); // hegel_zone_source_set_loader
using hegel_jank_fn_zone_source_set_version = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string); // hegel_zone_source_set_version
using hegel_jank_fn_zone_source_version = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zone_source *, hegel_jank_hegel_string *); // hegel_zone_source_version
using hegel_jank_fn_zoned_spec_free = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zoned_spec *); // hegel_zoned_spec_free
using hegel_jank_fn_zoned_spec_new = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zoned_spec * *); // hegel_zoned_spec_new
using hegel_jank_fn_zoned_spec_set_ambiguous = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zoned_spec *, std::uint32_t); // hegel_zoned_spec_set_ambiguous
using hegel_jank_fn_zoned_spec_set_civil_bounds = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zoned_spec *, hegel_jank_hegel_datetime, hegel_jank_hegel_datetime); // hegel_zoned_spec_set_civil_bounds
using hegel_jank_fn_zoned_spec_set_imaginary = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zoned_spec *, std::uint32_t); // hegel_zoned_spec_set_imaginary
using hegel_jank_fn_zoned_spec_set_instant_bounds = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zoned_spec *, hegel_jank_hegel_timestamp, hegel_jank_hegel_timestamp); // hegel_zoned_spec_set_instant_bounds
using hegel_jank_fn_zoned_spec_set_precision = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zoned_spec *, std::uint32_t); // hegel_zoned_spec_set_precision
using hegel_jank_fn_zoned_spec_validate = std::int32_t (*) (hegel_jank_hegel_context *, hegel_jank_hegel_zoned_spec *); // hegel_zoned_spec_validate
}

struct hegel_jank_bindings
{
  void *library{};
  hegel_jank_fn_add_observability_callback add_observability_callback{};
  hegel_jank_fn_antithesis_setup_complete antithesis_setup_complete{};
  hegel_jank_fn_collection_free collection_free{};
  hegel_jank_fn_collection_more collection_more{};
  hegel_jank_fn_collection_reject collection_reject{};
  hegel_jank_fn_context_free context_free{};
  hegel_jank_fn_context_last_error context_last_error{};
  hegel_jank_fn_context_new context_new{};
  hegel_jank_fn_context_set_error context_set_error{};
  hegel_jank_fn_date_options_free date_options_free{};
  hegel_jank_fn_date_options_new date_options_new{};
  hegel_jank_fn_date_options_set_months date_options_set_months{};
  hegel_jank_fn_date_options_set_weekdays date_options_set_weekdays{};
  hegel_jank_fn_event event{};
  hegel_jank_fn_event_value event_value{};
  hegel_jank_fn_failure_caveat failure_caveat{};
  hegel_jank_fn_failure_diagnostic failure_diagnostic{};
  hegel_jank_fn_failure_free failure_free{};
  hegel_jank_fn_failure_origin failure_origin{};
  hegel_jank_fn_failure_output failure_output{};
  hegel_jank_fn_failure_reproduction_blob failure_reproduction_blob{};
  hegel_jank_fn_format_date format_date{};
  hegel_jank_fn_format_datetime format_datetime{};
  hegel_jank_fn_format_duration format_duration{};
  hegel_jank_fn_format_offset format_offset{};
  hegel_jank_fn_format_span format_span{};
  hegel_jank_fn_format_time format_time{};
  hegel_jank_fn_format_timestamp format_timestamp{};
  hegel_jank_fn_format_zoned_datetime format_zoned_datetime{};
  hegel_jank_fn_generate_boolean generate_boolean{};
  hegel_jank_fn_generate_bytes generate_bytes{};
  hegel_jank_fn_generate_bytes_result_free generate_bytes_result_free{};
  hegel_jank_fn_generate_date generate_date{};
  hegel_jank_fn_generate_datetime generate_datetime{};
  hegel_jank_fn_generate_duration generate_duration{};
  hegel_jank_fn_generate_float generate_float{};
  hegel_jank_fn_generate_grammar generate_grammar{};
  hegel_jank_fn_generate_integer generate_integer{};
  hegel_jank_fn_generate_integer_big generate_integer_big{};
  hegel_jank_fn_generate_ipv4 generate_ipv4{};
  hegel_jank_fn_generate_ipv6 generate_ipv6{};
  hegel_jank_fn_generate_offset generate_offset{};
  hegel_jank_fn_generate_span generate_span{};
  hegel_jank_fn_generate_string generate_string{};
  hegel_jank_fn_generate_time generate_time{};
  hegel_jank_fn_generate_timestamp generate_timestamp{};
  hegel_jank_fn_generate_timezone generate_timezone{};
  hegel_jank_fn_generate_uuid generate_uuid{};
  hegel_jank_fn_generate_zoned_datetime generate_zoned_datetime{};
  hegel_jank_fn_generate_zoned_datetime_for_zone generate_zoned_datetime_for_zone{};
  hegel_jank_fn_grammar_builder_file grammar_builder_file{};
  hegel_jank_fn_grammar_builder_free grammar_builder_free{};
  hegel_jank_fn_grammar_builder_new grammar_builder_new{};
  hegel_jank_fn_grammar_builder_provide grammar_builder_provide{};
  hegel_jank_fn_grammar_draw_free grammar_draw_free{};
  hegel_jank_fn_grammar_draw_new grammar_draw_new{};
  hegel_jank_fn_grammar_draw_next grammar_draw_next{};
  hegel_jank_fn_grammar_draw_provide grammar_draw_provide{};
  hegel_jank_fn_grammar_draw_result grammar_draw_result{};
  hegel_jank_fn_grammar_free grammar_free{};
  hegel_jank_fn_grammar_new grammar_new{};
  hegel_jank_fn_grammar_placeholder grammar_placeholder{};
  hegel_jank_fn_label_combine label_combine{};
  hegel_jank_fn_label_from_name label_from_name{};
  hegel_jank_fn_mark_complete mark_complete{};
  hegel_jank_fn_new_collection new_collection{};
  hegel_jank_fn_new_pool new_pool{};
  hegel_jank_fn_new_recursion new_recursion{};
  hegel_jank_fn_new_repeat new_repeat{};
  hegel_jank_fn_new_state_machine new_state_machine{};
  hegel_jank_fn_next_test_case next_test_case{};
  hegel_jank_fn_note note{};
  hegel_jank_fn_output_stderr output_stderr{};
  hegel_jank_fn_output_stderr_callback output_stderr_callback{};
  hegel_jank_fn_owned_string_free owned_string_free{};
  hegel_jank_fn_pause_faults pause_faults{};
  hegel_jank_fn_pool_add pool_add{};
  hegel_jank_fn_pool_free pool_free{};
  hegel_jank_fn_pool_generate pool_generate{};
  hegel_jank_fn_pool_restore pool_restore{};
  hegel_jank_fn_printer_abort_speculative printer_abort_speculative{};
  hegel_jank_fn_printer_begin_group printer_begin_group{};
  hegel_jank_fn_printer_begin_speculative printer_begin_speculative{};
  hegel_jank_fn_printer_breakable printer_breakable{};
  hegel_jank_fn_printer_comment printer_comment{};
  hegel_jank_fn_printer_commit_speculative printer_commit_speculative{};
  hegel_jank_fn_printer_deferred printer_deferred{};
  hegel_jank_fn_printer_end_group printer_end_group{};
  hegel_jank_fn_printer_free printer_free{};
  hegel_jank_fn_printer_hard_break printer_hard_break{};
  hegel_jank_fn_printer_if_break printer_if_break{};
  hegel_jank_fn_printer_is_live printer_is_live{};
  hegel_jank_fn_printer_new printer_new{};
  hegel_jank_fn_printer_options_free printer_options_free{};
  hegel_jank_fn_printer_options_new printer_options_new{};
  hegel_jank_fn_printer_options_set_max_width printer_options_set_max_width{};
  hegel_jank_fn_printer_reflow printer_reflow{};
  hegel_jank_fn_printer_resolve printer_resolve{};
  hegel_jank_fn_printer_shift_indent printer_shift_indent{};
  hegel_jank_fn_printer_text printer_text{};
  hegel_jank_fn_printer_value printer_value{};
  hegel_jank_fn_printer_value_result_free printer_value_result_free{};
  hegel_jank_fn_recursion_branch recursion_branch{};
  hegel_jank_fn_recursion_finish recursion_finish{};
  hegel_jank_fn_recursion_free recursion_free{};
  hegel_jank_fn_recursion_leaf recursion_leaf{};
  hegel_jank_fn_recursion_retry recursion_retry{};
  hegel_jank_fn_reflow_options_free reflow_options_free{};
  hegel_jank_fn_reflow_options_new reflow_options_new{};
  hegel_jank_fn_remove_observability_callback remove_observability_callback{};
  hegel_jank_fn_repeat_failed repeat_failed{};
  hegel_jank_fn_repeat_free repeat_free{};
  hegel_jank_fn_repeat_more repeat_more{};
  hegel_jank_fn_run_free run_free{};
  hegel_jank_fn_run_result run_result{};
  hegel_jank_fn_run_result_error run_result_error{};
  hegel_jank_fn_run_result_error_kind run_result_error_kind{};
  hegel_jank_fn_run_result_failure run_result_failure{};
  hegel_jank_fn_run_result_failure_count run_result_failure_count{};
  hegel_jank_fn_run_result_free run_result_free{};
  hegel_jank_fn_run_result_status run_result_status{};
  hegel_jank_fn_run_set_observability_callback run_set_observability_callback{};
  hegel_jank_fn_run_start run_start{};
  hegel_jank_fn_run_start_blob run_start_blob{};
  hegel_jank_fn_set_default_profile set_default_profile{};
  hegel_jank_fn_set_default_zone_source set_default_zone_source{};
  hegel_jank_fn_set_unicode_version set_unicode_version{};
  hegel_jank_fn_settings_free settings_free{};
  hegel_jank_fn_settings_get_backend settings_get_backend{};
  hegel_jank_fn_settings_get_database settings_get_database{};
  hegel_jank_fn_settings_get_derandomize settings_get_derandomize{};
  hegel_jank_fn_settings_get_nondeterminism_strictness settings_get_nondeterminism_strictness{};
  hegel_jank_fn_settings_get_observability settings_get_observability{};
  hegel_jank_fn_settings_get_observability_phases settings_get_observability_phases{};
  hegel_jank_fn_settings_get_phases settings_get_phases{};
  hegel_jank_fn_settings_get_print_blob settings_get_print_blob{};
  hegel_jank_fn_settings_get_report_multiple_failures settings_get_report_multiple_failures{};
  hegel_jank_fn_settings_get_seed settings_get_seed{};
  hegel_jank_fn_settings_get_show_statistics settings_get_show_statistics{};
  hegel_jank_fn_settings_get_stop_on_first_failure settings_get_stop_on_first_failure{};
  hegel_jank_fn_settings_get_suppress_health_check settings_get_suppress_health_check{};
  hegel_jank_fn_settings_get_test_cases settings_get_test_cases{};
  hegel_jank_fn_settings_get_unbounded_choices settings_get_unbounded_choices{};
  hegel_jank_fn_settings_get_verbosity settings_get_verbosity{};
  hegel_jank_fn_settings_new settings_new{};
  hegel_jank_fn_settings_new_for_profile settings_new_for_profile{};
  hegel_jank_fn_settings_register_profile settings_register_profile{};
  hegel_jank_fn_settings_set_backend settings_set_backend{};
  hegel_jank_fn_settings_set_database settings_set_database{};
  hegel_jank_fn_settings_set_database_key settings_set_database_key{};
  hegel_jank_fn_settings_set_derandomize settings_set_derandomize{};
  hegel_jank_fn_settings_set_from_string settings_set_from_string{};
  hegel_jank_fn_settings_set_nondeterminism_strictness settings_set_nondeterminism_strictness{};
  hegel_jank_fn_settings_set_observability settings_set_observability{};
  hegel_jank_fn_settings_set_observability_phases settings_set_observability_phases{};
  hegel_jank_fn_settings_set_phases settings_set_phases{};
  hegel_jank_fn_settings_set_print_blob settings_set_print_blob{};
  hegel_jank_fn_settings_set_report_multiple_failures settings_set_report_multiple_failures{};
  hegel_jank_fn_settings_set_seed settings_set_seed{};
  hegel_jank_fn_settings_set_show_statistics settings_set_show_statistics{};
  hegel_jank_fn_settings_set_stop_on_first_failure settings_set_stop_on_first_failure{};
  hegel_jank_fn_settings_set_suppress_health_check settings_set_suppress_health_check{};
  hegel_jank_fn_settings_set_test_cases settings_set_test_cases{};
  hegel_jank_fn_settings_set_test_location settings_set_test_location{};
  hegel_jank_fn_settings_set_unbounded_choices settings_set_unbounded_choices{};
  hegel_jank_fn_settings_set_verbosity settings_set_verbosity{};
  hegel_jank_fn_span_spec_free span_spec_free{};
  hegel_jank_fn_span_spec_new span_spec_new{};
  hegel_jank_fn_span_spec_set_sign span_spec_set_sign{};
  hegel_jank_fn_span_spec_set_unit_bounds span_spec_set_unit_bounds{};
  hegel_jank_fn_span_spec_validate span_spec_validate{};
  hegel_jank_fn_start_span start_span{};
  hegel_jank_fn_state_machine_add_invariant state_machine_add_invariant{};
  hegel_jank_fn_state_machine_add_rule state_machine_add_rule{};
  hegel_jank_fn_state_machine_free state_machine_free{};
  hegel_jank_fn_state_machine_next_group state_machine_next_group{};
  hegel_jank_fn_state_machine_next_rule state_machine_next_rule{};
  hegel_jank_fn_state_machine_rule_rejected state_machine_rule_rejected{};
  hegel_jank_fn_state_machine_should_check_invariant state_machine_should_check_invariant{};
  hegel_jank_fn_state_machine_start state_machine_start{};
  hegel_jank_fn_stop_span stop_span{};
  hegel_jank_fn_string_generator_domain string_generator_domain{};
  hegel_jank_fn_string_generator_email string_generator_email{};
  hegel_jank_fn_string_generator_free string_generator_free{};
  hegel_jank_fn_string_generator_regex string_generator_regex{};
  hegel_jank_fn_string_generator_text string_generator_text{};
  hegel_jank_fn_string_generator_url string_generator_url{};
  hegel_jank_fn_target target{};
  hegel_jank_fn_test_case_block test_case_block{};
  hegel_jank_fn_test_case_clone test_case_clone{};
  hegel_jank_fn_test_case_free test_case_free{};
  hegel_jank_fn_test_case_from_blob test_case_from_blob{};
  hegel_jank_fn_test_case_printer test_case_printer{};
  hegel_jank_fn_test_case_set_observation_data test_case_set_observation_data{};
  hegel_jank_fn_test_case_set_observation_metadata test_case_set_observation_metadata{};
  hegel_jank_fn_test_case_set_worker test_case_set_worker{};
  hegel_jank_fn_test_case_wants_detail test_case_wants_detail{};
  hegel_jank_fn_test_case_wants_observation test_case_wants_observation{};
  hegel_jank_fn_test_case_wants_output test_case_wants_output{};
  hegel_jank_fn_timezone_info timezone_info{};
  hegel_jank_fn_timezone_info_in timezone_info_in{};
  hegel_jank_fn_timezone_offset_at timezone_offset_at{};
  hegel_jank_fn_timezone_offset_at_in timezone_offset_at_in{};
  hegel_jank_fn_timezone_resolve timezone_resolve{};
  hegel_jank_fn_timezone_resolve_in timezone_resolve_in{};
  hegel_jank_fn_timezone_spec_free timezone_spec_free{};
  hegel_jank_fn_timezone_spec_new timezone_spec_new{};
  hegel_jank_fn_timezone_spec_set_legacy timezone_spec_set_legacy{};
  hegel_jank_fn_timezone_spec_set_links timezone_spec_set_links{};
  hegel_jank_fn_timezone_spec_set_names timezone_spec_set_names{};
  hegel_jank_fn_timezone_spec_set_opaque timezone_spec_set_opaque{};
  hegel_jank_fn_timezone_spec_set_source timezone_spec_set_source{};
  hegel_jank_fn_timezone_spec_set_unknown timezone_spec_set_unknown{};
  hegel_jank_fn_timezone_spec_validate timezone_spec_validate{};
  hegel_jank_fn_tzdb_version tzdb_version{};
  hegel_jank_fn_unpause_faults unpause_faults{};
  hegel_jank_fn_validate_date validate_date{};
  hegel_jank_fn_validate_datetime validate_datetime{};
  hegel_jank_fn_validate_duration validate_duration{};
  hegel_jank_fn_validate_offset validate_offset{};
  hegel_jank_fn_validate_time validate_time{};
  hegel_jank_fn_validate_timestamp validate_timestamp{};
  hegel_jank_fn_version version{};
  hegel_jank_fn_zone_source_add_link zone_source_add_link{};
  hegel_jank_fn_zone_source_add_oracle zone_source_add_oracle{};
  hegel_jank_fn_zone_source_add_tzif zone_source_add_tzif{};
  hegel_jank_fn_zone_source_add_zone zone_source_add_zone{};
  hegel_jank_fn_zone_source_bundled zone_source_bundled{};
  hegel_jank_fn_zone_source_declare zone_source_declare{};
  hegel_jank_fn_zone_source_free zone_source_free{};
  hegel_jank_fn_zone_source_name zone_source_name{};
  hegel_jank_fn_zone_source_name_count zone_source_name_count{};
  hegel_jank_fn_zone_source_new zone_source_new{};
  hegel_jank_fn_zone_source_set_loader zone_source_set_loader{};
  hegel_jank_fn_zone_source_set_version zone_source_set_version{};
  hegel_jank_fn_zone_source_version zone_source_version{};
  hegel_jank_fn_zoned_spec_free zoned_spec_free{};
  hegel_jank_fn_zoned_spec_new zoned_spec_new{};
  hegel_jank_fn_zoned_spec_set_ambiguous zoned_spec_set_ambiguous{};
  hegel_jank_fn_zoned_spec_set_civil_bounds zoned_spec_set_civil_bounds{};
  hegel_jank_fn_zoned_spec_set_imaginary zoned_spec_set_imaginary{};
  hegel_jank_fn_zoned_spec_set_instant_bounds zoned_spec_set_instant_bounds{};
  hegel_jank_fn_zoned_spec_set_precision zoned_spec_set_precision{};
  hegel_jank_fn_zoned_spec_validate zoned_spec_validate{};
};

inline hegel_jank_bindings *hegel_jank_active_bindings{};

inline void *hegel_jank_open_library(std::string const &path)
{
#if defined(_WIN32)
  auto handle = LoadLibraryA(path.c_str());
  if(handle == nullptr) { throw std::runtime_error{"LoadLibraryA failed for " + path}; }
  return reinterpret_cast<void *>(handle);
#else
  auto handle = dlopen(path.c_str(), RTLD_NOW | RTLD_LOCAL);
  if(handle == nullptr) { throw std::runtime_error{dlerror()}; }
  return handle;
#endif
}

inline void *hegel_jank_find_symbol(void *library, char const *symbol)
{
#if defined(_WIN32)
  auto address = GetProcAddress(reinterpret_cast<HMODULE>(library), symbol);
#else
  dlerror();
  auto address = dlsym(library, symbol);
#endif
  if(address == nullptr) { throw std::runtime_error{std::string{"libhegel symbol not found: "} + symbol}; }
  return reinterpret_cast<void *>(address);
}

inline hegel_jank_bindings *hegel_jank_load_bindings(std::string const &path)
{
  if(hegel_jank_active_bindings != nullptr) { return hegel_jank_active_bindings; }
  auto *bindings = new hegel_jank_bindings{};
  bindings->library = hegel_jank_open_library(path);
  bindings->add_observability_callback = reinterpret_cast<hegel_jank_fn_add_observability_callback>(hegel_jank_find_symbol(bindings->library, "hegel_add_observability_callback"));
  bindings->antithesis_setup_complete = reinterpret_cast<hegel_jank_fn_antithesis_setup_complete>(hegel_jank_find_symbol(bindings->library, "hegel_antithesis_setup_complete"));
  bindings->collection_free = reinterpret_cast<hegel_jank_fn_collection_free>(hegel_jank_find_symbol(bindings->library, "hegel_collection_free"));
  bindings->collection_more = reinterpret_cast<hegel_jank_fn_collection_more>(hegel_jank_find_symbol(bindings->library, "hegel_collection_more"));
  bindings->collection_reject = reinterpret_cast<hegel_jank_fn_collection_reject>(hegel_jank_find_symbol(bindings->library, "hegel_collection_reject"));
  bindings->context_free = reinterpret_cast<hegel_jank_fn_context_free>(hegel_jank_find_symbol(bindings->library, "hegel_context_free"));
  bindings->context_last_error = reinterpret_cast<hegel_jank_fn_context_last_error>(hegel_jank_find_symbol(bindings->library, "hegel_context_last_error"));
  bindings->context_new = reinterpret_cast<hegel_jank_fn_context_new>(hegel_jank_find_symbol(bindings->library, "hegel_context_new"));
  bindings->context_set_error = reinterpret_cast<hegel_jank_fn_context_set_error>(hegel_jank_find_symbol(bindings->library, "hegel_context_set_error"));
  bindings->date_options_free = reinterpret_cast<hegel_jank_fn_date_options_free>(hegel_jank_find_symbol(bindings->library, "hegel_date_options_free"));
  bindings->date_options_new = reinterpret_cast<hegel_jank_fn_date_options_new>(hegel_jank_find_symbol(bindings->library, "hegel_date_options_new"));
  bindings->date_options_set_months = reinterpret_cast<hegel_jank_fn_date_options_set_months>(hegel_jank_find_symbol(bindings->library, "hegel_date_options_set_months"));
  bindings->date_options_set_weekdays = reinterpret_cast<hegel_jank_fn_date_options_set_weekdays>(hegel_jank_find_symbol(bindings->library, "hegel_date_options_set_weekdays"));
  bindings->event = reinterpret_cast<hegel_jank_fn_event>(hegel_jank_find_symbol(bindings->library, "hegel_event"));
  bindings->event_value = reinterpret_cast<hegel_jank_fn_event_value>(hegel_jank_find_symbol(bindings->library, "hegel_event_value"));
  bindings->failure_caveat = reinterpret_cast<hegel_jank_fn_failure_caveat>(hegel_jank_find_symbol(bindings->library, "hegel_failure_caveat"));
  bindings->failure_diagnostic = reinterpret_cast<hegel_jank_fn_failure_diagnostic>(hegel_jank_find_symbol(bindings->library, "hegel_failure_diagnostic"));
  bindings->failure_free = reinterpret_cast<hegel_jank_fn_failure_free>(hegel_jank_find_symbol(bindings->library, "hegel_failure_free"));
  bindings->failure_origin = reinterpret_cast<hegel_jank_fn_failure_origin>(hegel_jank_find_symbol(bindings->library, "hegel_failure_origin"));
  bindings->failure_output = reinterpret_cast<hegel_jank_fn_failure_output>(hegel_jank_find_symbol(bindings->library, "hegel_failure_output"));
  bindings->failure_reproduction_blob = reinterpret_cast<hegel_jank_fn_failure_reproduction_blob>(hegel_jank_find_symbol(bindings->library, "hegel_failure_reproduction_blob"));
  bindings->format_date = reinterpret_cast<hegel_jank_fn_format_date>(hegel_jank_find_symbol(bindings->library, "hegel_format_date"));
  bindings->format_datetime = reinterpret_cast<hegel_jank_fn_format_datetime>(hegel_jank_find_symbol(bindings->library, "hegel_format_datetime"));
  bindings->format_duration = reinterpret_cast<hegel_jank_fn_format_duration>(hegel_jank_find_symbol(bindings->library, "hegel_format_duration"));
  bindings->format_offset = reinterpret_cast<hegel_jank_fn_format_offset>(hegel_jank_find_symbol(bindings->library, "hegel_format_offset"));
  bindings->format_span = reinterpret_cast<hegel_jank_fn_format_span>(hegel_jank_find_symbol(bindings->library, "hegel_format_span"));
  bindings->format_time = reinterpret_cast<hegel_jank_fn_format_time>(hegel_jank_find_symbol(bindings->library, "hegel_format_time"));
  bindings->format_timestamp = reinterpret_cast<hegel_jank_fn_format_timestamp>(hegel_jank_find_symbol(bindings->library, "hegel_format_timestamp"));
  bindings->format_zoned_datetime = reinterpret_cast<hegel_jank_fn_format_zoned_datetime>(hegel_jank_find_symbol(bindings->library, "hegel_format_zoned_datetime"));
  bindings->generate_boolean = reinterpret_cast<hegel_jank_fn_generate_boolean>(hegel_jank_find_symbol(bindings->library, "hegel_generate_boolean"));
  bindings->generate_bytes = reinterpret_cast<hegel_jank_fn_generate_bytes>(hegel_jank_find_symbol(bindings->library, "hegel_generate_bytes"));
  bindings->generate_bytes_result_free = reinterpret_cast<hegel_jank_fn_generate_bytes_result_free>(hegel_jank_find_symbol(bindings->library, "hegel_generate_bytes_result_free"));
  bindings->generate_date = reinterpret_cast<hegel_jank_fn_generate_date>(hegel_jank_find_symbol(bindings->library, "hegel_generate_date"));
  bindings->generate_datetime = reinterpret_cast<hegel_jank_fn_generate_datetime>(hegel_jank_find_symbol(bindings->library, "hegel_generate_datetime"));
  bindings->generate_duration = reinterpret_cast<hegel_jank_fn_generate_duration>(hegel_jank_find_symbol(bindings->library, "hegel_generate_duration"));
  bindings->generate_float = reinterpret_cast<hegel_jank_fn_generate_float>(hegel_jank_find_symbol(bindings->library, "hegel_generate_float"));
  bindings->generate_grammar = reinterpret_cast<hegel_jank_fn_generate_grammar>(hegel_jank_find_symbol(bindings->library, "hegel_generate_grammar"));
  bindings->generate_integer = reinterpret_cast<hegel_jank_fn_generate_integer>(hegel_jank_find_symbol(bindings->library, "hegel_generate_integer"));
  bindings->generate_integer_big = reinterpret_cast<hegel_jank_fn_generate_integer_big>(hegel_jank_find_symbol(bindings->library, "hegel_generate_integer_big"));
  bindings->generate_ipv4 = reinterpret_cast<hegel_jank_fn_generate_ipv4>(hegel_jank_find_symbol(bindings->library, "hegel_generate_ipv4"));
  bindings->generate_ipv6 = reinterpret_cast<hegel_jank_fn_generate_ipv6>(hegel_jank_find_symbol(bindings->library, "hegel_generate_ipv6"));
  bindings->generate_offset = reinterpret_cast<hegel_jank_fn_generate_offset>(hegel_jank_find_symbol(bindings->library, "hegel_generate_offset"));
  bindings->generate_span = reinterpret_cast<hegel_jank_fn_generate_span>(hegel_jank_find_symbol(bindings->library, "hegel_generate_span"));
  bindings->generate_string = reinterpret_cast<hegel_jank_fn_generate_string>(hegel_jank_find_symbol(bindings->library, "hegel_generate_string"));
  bindings->generate_time = reinterpret_cast<hegel_jank_fn_generate_time>(hegel_jank_find_symbol(bindings->library, "hegel_generate_time"));
  bindings->generate_timestamp = reinterpret_cast<hegel_jank_fn_generate_timestamp>(hegel_jank_find_symbol(bindings->library, "hegel_generate_timestamp"));
  bindings->generate_timezone = reinterpret_cast<hegel_jank_fn_generate_timezone>(hegel_jank_find_symbol(bindings->library, "hegel_generate_timezone"));
  bindings->generate_uuid = reinterpret_cast<hegel_jank_fn_generate_uuid>(hegel_jank_find_symbol(bindings->library, "hegel_generate_uuid"));
  bindings->generate_zoned_datetime = reinterpret_cast<hegel_jank_fn_generate_zoned_datetime>(hegel_jank_find_symbol(bindings->library, "hegel_generate_zoned_datetime"));
  bindings->generate_zoned_datetime_for_zone = reinterpret_cast<hegel_jank_fn_generate_zoned_datetime_for_zone>(hegel_jank_find_symbol(bindings->library, "hegel_generate_zoned_datetime_for_zone"));
  bindings->grammar_builder_file = reinterpret_cast<hegel_jank_fn_grammar_builder_file>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_builder_file"));
  bindings->grammar_builder_free = reinterpret_cast<hegel_jank_fn_grammar_builder_free>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_builder_free"));
  bindings->grammar_builder_new = reinterpret_cast<hegel_jank_fn_grammar_builder_new>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_builder_new"));
  bindings->grammar_builder_provide = reinterpret_cast<hegel_jank_fn_grammar_builder_provide>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_builder_provide"));
  bindings->grammar_draw_free = reinterpret_cast<hegel_jank_fn_grammar_draw_free>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_draw_free"));
  bindings->grammar_draw_new = reinterpret_cast<hegel_jank_fn_grammar_draw_new>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_draw_new"));
  bindings->grammar_draw_next = reinterpret_cast<hegel_jank_fn_grammar_draw_next>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_draw_next"));
  bindings->grammar_draw_provide = reinterpret_cast<hegel_jank_fn_grammar_draw_provide>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_draw_provide"));
  bindings->grammar_draw_result = reinterpret_cast<hegel_jank_fn_grammar_draw_result>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_draw_result"));
  bindings->grammar_free = reinterpret_cast<hegel_jank_fn_grammar_free>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_free"));
  bindings->grammar_new = reinterpret_cast<hegel_jank_fn_grammar_new>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_new"));
  bindings->grammar_placeholder = reinterpret_cast<hegel_jank_fn_grammar_placeholder>(hegel_jank_find_symbol(bindings->library, "hegel_grammar_placeholder"));
  bindings->label_combine = reinterpret_cast<hegel_jank_fn_label_combine>(hegel_jank_find_symbol(bindings->library, "hegel_label_combine"));
  bindings->label_from_name = reinterpret_cast<hegel_jank_fn_label_from_name>(hegel_jank_find_symbol(bindings->library, "hegel_label_from_name"));
  bindings->mark_complete = reinterpret_cast<hegel_jank_fn_mark_complete>(hegel_jank_find_symbol(bindings->library, "hegel_mark_complete"));
  bindings->new_collection = reinterpret_cast<hegel_jank_fn_new_collection>(hegel_jank_find_symbol(bindings->library, "hegel_new_collection"));
  bindings->new_pool = reinterpret_cast<hegel_jank_fn_new_pool>(hegel_jank_find_symbol(bindings->library, "hegel_new_pool"));
  bindings->new_recursion = reinterpret_cast<hegel_jank_fn_new_recursion>(hegel_jank_find_symbol(bindings->library, "hegel_new_recursion"));
  bindings->new_repeat = reinterpret_cast<hegel_jank_fn_new_repeat>(hegel_jank_find_symbol(bindings->library, "hegel_new_repeat"));
  bindings->new_state_machine = reinterpret_cast<hegel_jank_fn_new_state_machine>(hegel_jank_find_symbol(bindings->library, "hegel_new_state_machine"));
  bindings->next_test_case = reinterpret_cast<hegel_jank_fn_next_test_case>(hegel_jank_find_symbol(bindings->library, "hegel_next_test_case"));
  bindings->note = reinterpret_cast<hegel_jank_fn_note>(hegel_jank_find_symbol(bindings->library, "hegel_note"));
  bindings->output_stderr = reinterpret_cast<hegel_jank_fn_output_stderr>(hegel_jank_find_symbol(bindings->library, "hegel_output_stderr"));
  bindings->output_stderr_callback = reinterpret_cast<hegel_jank_fn_output_stderr_callback>(hegel_jank_find_symbol(bindings->library, "hegel_output_stderr_callback"));
  bindings->owned_string_free = reinterpret_cast<hegel_jank_fn_owned_string_free>(hegel_jank_find_symbol(bindings->library, "hegel_owned_string_free"));
  bindings->pause_faults = reinterpret_cast<hegel_jank_fn_pause_faults>(hegel_jank_find_symbol(bindings->library, "hegel_pause_faults"));
  bindings->pool_add = reinterpret_cast<hegel_jank_fn_pool_add>(hegel_jank_find_symbol(bindings->library, "hegel_pool_add"));
  bindings->pool_free = reinterpret_cast<hegel_jank_fn_pool_free>(hegel_jank_find_symbol(bindings->library, "hegel_pool_free"));
  bindings->pool_generate = reinterpret_cast<hegel_jank_fn_pool_generate>(hegel_jank_find_symbol(bindings->library, "hegel_pool_generate"));
  bindings->pool_restore = reinterpret_cast<hegel_jank_fn_pool_restore>(hegel_jank_find_symbol(bindings->library, "hegel_pool_restore"));
  bindings->printer_abort_speculative = reinterpret_cast<hegel_jank_fn_printer_abort_speculative>(hegel_jank_find_symbol(bindings->library, "hegel_printer_abort_speculative"));
  bindings->printer_begin_group = reinterpret_cast<hegel_jank_fn_printer_begin_group>(hegel_jank_find_symbol(bindings->library, "hegel_printer_begin_group"));
  bindings->printer_begin_speculative = reinterpret_cast<hegel_jank_fn_printer_begin_speculative>(hegel_jank_find_symbol(bindings->library, "hegel_printer_begin_speculative"));
  bindings->printer_breakable = reinterpret_cast<hegel_jank_fn_printer_breakable>(hegel_jank_find_symbol(bindings->library, "hegel_printer_breakable"));
  bindings->printer_comment = reinterpret_cast<hegel_jank_fn_printer_comment>(hegel_jank_find_symbol(bindings->library, "hegel_printer_comment"));
  bindings->printer_commit_speculative = reinterpret_cast<hegel_jank_fn_printer_commit_speculative>(hegel_jank_find_symbol(bindings->library, "hegel_printer_commit_speculative"));
  bindings->printer_deferred = reinterpret_cast<hegel_jank_fn_printer_deferred>(hegel_jank_find_symbol(bindings->library, "hegel_printer_deferred"));
  bindings->printer_end_group = reinterpret_cast<hegel_jank_fn_printer_end_group>(hegel_jank_find_symbol(bindings->library, "hegel_printer_end_group"));
  bindings->printer_free = reinterpret_cast<hegel_jank_fn_printer_free>(hegel_jank_find_symbol(bindings->library, "hegel_printer_free"));
  bindings->printer_hard_break = reinterpret_cast<hegel_jank_fn_printer_hard_break>(hegel_jank_find_symbol(bindings->library, "hegel_printer_hard_break"));
  bindings->printer_if_break = reinterpret_cast<hegel_jank_fn_printer_if_break>(hegel_jank_find_symbol(bindings->library, "hegel_printer_if_break"));
  bindings->printer_is_live = reinterpret_cast<hegel_jank_fn_printer_is_live>(hegel_jank_find_symbol(bindings->library, "hegel_printer_is_live"));
  bindings->printer_new = reinterpret_cast<hegel_jank_fn_printer_new>(hegel_jank_find_symbol(bindings->library, "hegel_printer_new"));
  bindings->printer_options_free = reinterpret_cast<hegel_jank_fn_printer_options_free>(hegel_jank_find_symbol(bindings->library, "hegel_printer_options_free"));
  bindings->printer_options_new = reinterpret_cast<hegel_jank_fn_printer_options_new>(hegel_jank_find_symbol(bindings->library, "hegel_printer_options_new"));
  bindings->printer_options_set_max_width = reinterpret_cast<hegel_jank_fn_printer_options_set_max_width>(hegel_jank_find_symbol(bindings->library, "hegel_printer_options_set_max_width"));
  bindings->printer_reflow = reinterpret_cast<hegel_jank_fn_printer_reflow>(hegel_jank_find_symbol(bindings->library, "hegel_printer_reflow"));
  bindings->printer_resolve = reinterpret_cast<hegel_jank_fn_printer_resolve>(hegel_jank_find_symbol(bindings->library, "hegel_printer_resolve"));
  bindings->printer_shift_indent = reinterpret_cast<hegel_jank_fn_printer_shift_indent>(hegel_jank_find_symbol(bindings->library, "hegel_printer_shift_indent"));
  bindings->printer_text = reinterpret_cast<hegel_jank_fn_printer_text>(hegel_jank_find_symbol(bindings->library, "hegel_printer_text"));
  bindings->printer_value = reinterpret_cast<hegel_jank_fn_printer_value>(hegel_jank_find_symbol(bindings->library, "hegel_printer_value"));
  bindings->printer_value_result_free = reinterpret_cast<hegel_jank_fn_printer_value_result_free>(hegel_jank_find_symbol(bindings->library, "hegel_printer_value_result_free"));
  bindings->recursion_branch = reinterpret_cast<hegel_jank_fn_recursion_branch>(hegel_jank_find_symbol(bindings->library, "hegel_recursion_branch"));
  bindings->recursion_finish = reinterpret_cast<hegel_jank_fn_recursion_finish>(hegel_jank_find_symbol(bindings->library, "hegel_recursion_finish"));
  bindings->recursion_free = reinterpret_cast<hegel_jank_fn_recursion_free>(hegel_jank_find_symbol(bindings->library, "hegel_recursion_free"));
  bindings->recursion_leaf = reinterpret_cast<hegel_jank_fn_recursion_leaf>(hegel_jank_find_symbol(bindings->library, "hegel_recursion_leaf"));
  bindings->recursion_retry = reinterpret_cast<hegel_jank_fn_recursion_retry>(hegel_jank_find_symbol(bindings->library, "hegel_recursion_retry"));
  bindings->reflow_options_free = reinterpret_cast<hegel_jank_fn_reflow_options_free>(hegel_jank_find_symbol(bindings->library, "hegel_reflow_options_free"));
  bindings->reflow_options_new = reinterpret_cast<hegel_jank_fn_reflow_options_new>(hegel_jank_find_symbol(bindings->library, "hegel_reflow_options_new"));
  bindings->remove_observability_callback = reinterpret_cast<hegel_jank_fn_remove_observability_callback>(hegel_jank_find_symbol(bindings->library, "hegel_remove_observability_callback"));
  bindings->repeat_failed = reinterpret_cast<hegel_jank_fn_repeat_failed>(hegel_jank_find_symbol(bindings->library, "hegel_repeat_failed"));
  bindings->repeat_free = reinterpret_cast<hegel_jank_fn_repeat_free>(hegel_jank_find_symbol(bindings->library, "hegel_repeat_free"));
  bindings->repeat_more = reinterpret_cast<hegel_jank_fn_repeat_more>(hegel_jank_find_symbol(bindings->library, "hegel_repeat_more"));
  bindings->run_free = reinterpret_cast<hegel_jank_fn_run_free>(hegel_jank_find_symbol(bindings->library, "hegel_run_free"));
  bindings->run_result = reinterpret_cast<hegel_jank_fn_run_result>(hegel_jank_find_symbol(bindings->library, "hegel_run_result"));
  bindings->run_result_error = reinterpret_cast<hegel_jank_fn_run_result_error>(hegel_jank_find_symbol(bindings->library, "hegel_run_result_error"));
  bindings->run_result_error_kind = reinterpret_cast<hegel_jank_fn_run_result_error_kind>(hegel_jank_find_symbol(bindings->library, "hegel_run_result_error_kind"));
  bindings->run_result_failure = reinterpret_cast<hegel_jank_fn_run_result_failure>(hegel_jank_find_symbol(bindings->library, "hegel_run_result_failure"));
  bindings->run_result_failure_count = reinterpret_cast<hegel_jank_fn_run_result_failure_count>(hegel_jank_find_symbol(bindings->library, "hegel_run_result_failure_count"));
  bindings->run_result_free = reinterpret_cast<hegel_jank_fn_run_result_free>(hegel_jank_find_symbol(bindings->library, "hegel_run_result_free"));
  bindings->run_result_status = reinterpret_cast<hegel_jank_fn_run_result_status>(hegel_jank_find_symbol(bindings->library, "hegel_run_result_status"));
  bindings->run_set_observability_callback = reinterpret_cast<hegel_jank_fn_run_set_observability_callback>(hegel_jank_find_symbol(bindings->library, "hegel_run_set_observability_callback"));
  bindings->run_start = reinterpret_cast<hegel_jank_fn_run_start>(hegel_jank_find_symbol(bindings->library, "hegel_run_start"));
  bindings->run_start_blob = reinterpret_cast<hegel_jank_fn_run_start_blob>(hegel_jank_find_symbol(bindings->library, "hegel_run_start_blob"));
  bindings->set_default_profile = reinterpret_cast<hegel_jank_fn_set_default_profile>(hegel_jank_find_symbol(bindings->library, "hegel_set_default_profile"));
  bindings->set_default_zone_source = reinterpret_cast<hegel_jank_fn_set_default_zone_source>(hegel_jank_find_symbol(bindings->library, "hegel_set_default_zone_source"));
  bindings->set_unicode_version = reinterpret_cast<hegel_jank_fn_set_unicode_version>(hegel_jank_find_symbol(bindings->library, "hegel_set_unicode_version"));
  bindings->settings_free = reinterpret_cast<hegel_jank_fn_settings_free>(hegel_jank_find_symbol(bindings->library, "hegel_settings_free"));
  bindings->settings_get_backend = reinterpret_cast<hegel_jank_fn_settings_get_backend>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_backend"));
  bindings->settings_get_database = reinterpret_cast<hegel_jank_fn_settings_get_database>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_database"));
  bindings->settings_get_derandomize = reinterpret_cast<hegel_jank_fn_settings_get_derandomize>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_derandomize"));
  bindings->settings_get_nondeterminism_strictness = reinterpret_cast<hegel_jank_fn_settings_get_nondeterminism_strictness>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_nondeterminism_strictness"));
  bindings->settings_get_observability = reinterpret_cast<hegel_jank_fn_settings_get_observability>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_observability"));
  bindings->settings_get_observability_phases = reinterpret_cast<hegel_jank_fn_settings_get_observability_phases>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_observability_phases"));
  bindings->settings_get_phases = reinterpret_cast<hegel_jank_fn_settings_get_phases>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_phases"));
  bindings->settings_get_print_blob = reinterpret_cast<hegel_jank_fn_settings_get_print_blob>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_print_blob"));
  bindings->settings_get_report_multiple_failures = reinterpret_cast<hegel_jank_fn_settings_get_report_multiple_failures>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_report_multiple_failures"));
  bindings->settings_get_seed = reinterpret_cast<hegel_jank_fn_settings_get_seed>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_seed"));
  bindings->settings_get_show_statistics = reinterpret_cast<hegel_jank_fn_settings_get_show_statistics>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_show_statistics"));
  bindings->settings_get_stop_on_first_failure = reinterpret_cast<hegel_jank_fn_settings_get_stop_on_first_failure>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_stop_on_first_failure"));
  bindings->settings_get_suppress_health_check = reinterpret_cast<hegel_jank_fn_settings_get_suppress_health_check>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_suppress_health_check"));
  bindings->settings_get_test_cases = reinterpret_cast<hegel_jank_fn_settings_get_test_cases>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_test_cases"));
  bindings->settings_get_unbounded_choices = reinterpret_cast<hegel_jank_fn_settings_get_unbounded_choices>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_unbounded_choices"));
  bindings->settings_get_verbosity = reinterpret_cast<hegel_jank_fn_settings_get_verbosity>(hegel_jank_find_symbol(bindings->library, "hegel_settings_get_verbosity"));
  bindings->settings_new = reinterpret_cast<hegel_jank_fn_settings_new>(hegel_jank_find_symbol(bindings->library, "hegel_settings_new"));
  bindings->settings_new_for_profile = reinterpret_cast<hegel_jank_fn_settings_new_for_profile>(hegel_jank_find_symbol(bindings->library, "hegel_settings_new_for_profile"));
  bindings->settings_register_profile = reinterpret_cast<hegel_jank_fn_settings_register_profile>(hegel_jank_find_symbol(bindings->library, "hegel_settings_register_profile"));
  bindings->settings_set_backend = reinterpret_cast<hegel_jank_fn_settings_set_backend>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_backend"));
  bindings->settings_set_database = reinterpret_cast<hegel_jank_fn_settings_set_database>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_database"));
  bindings->settings_set_database_key = reinterpret_cast<hegel_jank_fn_settings_set_database_key>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_database_key"));
  bindings->settings_set_derandomize = reinterpret_cast<hegel_jank_fn_settings_set_derandomize>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_derandomize"));
  bindings->settings_set_from_string = reinterpret_cast<hegel_jank_fn_settings_set_from_string>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_from_string"));
  bindings->settings_set_nondeterminism_strictness = reinterpret_cast<hegel_jank_fn_settings_set_nondeterminism_strictness>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_nondeterminism_strictness"));
  bindings->settings_set_observability = reinterpret_cast<hegel_jank_fn_settings_set_observability>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_observability"));
  bindings->settings_set_observability_phases = reinterpret_cast<hegel_jank_fn_settings_set_observability_phases>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_observability_phases"));
  bindings->settings_set_phases = reinterpret_cast<hegel_jank_fn_settings_set_phases>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_phases"));
  bindings->settings_set_print_blob = reinterpret_cast<hegel_jank_fn_settings_set_print_blob>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_print_blob"));
  bindings->settings_set_report_multiple_failures = reinterpret_cast<hegel_jank_fn_settings_set_report_multiple_failures>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_report_multiple_failures"));
  bindings->settings_set_seed = reinterpret_cast<hegel_jank_fn_settings_set_seed>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_seed"));
  bindings->settings_set_show_statistics = reinterpret_cast<hegel_jank_fn_settings_set_show_statistics>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_show_statistics"));
  bindings->settings_set_stop_on_first_failure = reinterpret_cast<hegel_jank_fn_settings_set_stop_on_first_failure>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_stop_on_first_failure"));
  bindings->settings_set_suppress_health_check = reinterpret_cast<hegel_jank_fn_settings_set_suppress_health_check>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_suppress_health_check"));
  bindings->settings_set_test_cases = reinterpret_cast<hegel_jank_fn_settings_set_test_cases>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_test_cases"));
  bindings->settings_set_test_location = reinterpret_cast<hegel_jank_fn_settings_set_test_location>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_test_location"));
  bindings->settings_set_unbounded_choices = reinterpret_cast<hegel_jank_fn_settings_set_unbounded_choices>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_unbounded_choices"));
  bindings->settings_set_verbosity = reinterpret_cast<hegel_jank_fn_settings_set_verbosity>(hegel_jank_find_symbol(bindings->library, "hegel_settings_set_verbosity"));
  bindings->span_spec_free = reinterpret_cast<hegel_jank_fn_span_spec_free>(hegel_jank_find_symbol(bindings->library, "hegel_span_spec_free"));
  bindings->span_spec_new = reinterpret_cast<hegel_jank_fn_span_spec_new>(hegel_jank_find_symbol(bindings->library, "hegel_span_spec_new"));
  bindings->span_spec_set_sign = reinterpret_cast<hegel_jank_fn_span_spec_set_sign>(hegel_jank_find_symbol(bindings->library, "hegel_span_spec_set_sign"));
  bindings->span_spec_set_unit_bounds = reinterpret_cast<hegel_jank_fn_span_spec_set_unit_bounds>(hegel_jank_find_symbol(bindings->library, "hegel_span_spec_set_unit_bounds"));
  bindings->span_spec_validate = reinterpret_cast<hegel_jank_fn_span_spec_validate>(hegel_jank_find_symbol(bindings->library, "hegel_span_spec_validate"));
  bindings->start_span = reinterpret_cast<hegel_jank_fn_start_span>(hegel_jank_find_symbol(bindings->library, "hegel_start_span"));
  bindings->state_machine_add_invariant = reinterpret_cast<hegel_jank_fn_state_machine_add_invariant>(hegel_jank_find_symbol(bindings->library, "hegel_state_machine_add_invariant"));
  bindings->state_machine_add_rule = reinterpret_cast<hegel_jank_fn_state_machine_add_rule>(hegel_jank_find_symbol(bindings->library, "hegel_state_machine_add_rule"));
  bindings->state_machine_free = reinterpret_cast<hegel_jank_fn_state_machine_free>(hegel_jank_find_symbol(bindings->library, "hegel_state_machine_free"));
  bindings->state_machine_next_group = reinterpret_cast<hegel_jank_fn_state_machine_next_group>(hegel_jank_find_symbol(bindings->library, "hegel_state_machine_next_group"));
  bindings->state_machine_next_rule = reinterpret_cast<hegel_jank_fn_state_machine_next_rule>(hegel_jank_find_symbol(bindings->library, "hegel_state_machine_next_rule"));
  bindings->state_machine_rule_rejected = reinterpret_cast<hegel_jank_fn_state_machine_rule_rejected>(hegel_jank_find_symbol(bindings->library, "hegel_state_machine_rule_rejected"));
  bindings->state_machine_should_check_invariant = reinterpret_cast<hegel_jank_fn_state_machine_should_check_invariant>(hegel_jank_find_symbol(bindings->library, "hegel_state_machine_should_check_invariant"));
  bindings->state_machine_start = reinterpret_cast<hegel_jank_fn_state_machine_start>(hegel_jank_find_symbol(bindings->library, "hegel_state_machine_start"));
  bindings->stop_span = reinterpret_cast<hegel_jank_fn_stop_span>(hegel_jank_find_symbol(bindings->library, "hegel_stop_span"));
  bindings->string_generator_domain = reinterpret_cast<hegel_jank_fn_string_generator_domain>(hegel_jank_find_symbol(bindings->library, "hegel_string_generator_domain"));
  bindings->string_generator_email = reinterpret_cast<hegel_jank_fn_string_generator_email>(hegel_jank_find_symbol(bindings->library, "hegel_string_generator_email"));
  bindings->string_generator_free = reinterpret_cast<hegel_jank_fn_string_generator_free>(hegel_jank_find_symbol(bindings->library, "hegel_string_generator_free"));
  bindings->string_generator_regex = reinterpret_cast<hegel_jank_fn_string_generator_regex>(hegel_jank_find_symbol(bindings->library, "hegel_string_generator_regex"));
  bindings->string_generator_text = reinterpret_cast<hegel_jank_fn_string_generator_text>(hegel_jank_find_symbol(bindings->library, "hegel_string_generator_text"));
  bindings->string_generator_url = reinterpret_cast<hegel_jank_fn_string_generator_url>(hegel_jank_find_symbol(bindings->library, "hegel_string_generator_url"));
  bindings->target = reinterpret_cast<hegel_jank_fn_target>(hegel_jank_find_symbol(bindings->library, "hegel_target"));
  bindings->test_case_block = reinterpret_cast<hegel_jank_fn_test_case_block>(hegel_jank_find_symbol(bindings->library, "hegel_test_case_block"));
  bindings->test_case_clone = reinterpret_cast<hegel_jank_fn_test_case_clone>(hegel_jank_find_symbol(bindings->library, "hegel_test_case_clone"));
  bindings->test_case_free = reinterpret_cast<hegel_jank_fn_test_case_free>(hegel_jank_find_symbol(bindings->library, "hegel_test_case_free"));
  bindings->test_case_from_blob = reinterpret_cast<hegel_jank_fn_test_case_from_blob>(hegel_jank_find_symbol(bindings->library, "hegel_test_case_from_blob"));
  bindings->test_case_printer = reinterpret_cast<hegel_jank_fn_test_case_printer>(hegel_jank_find_symbol(bindings->library, "hegel_test_case_printer"));
  bindings->test_case_set_observation_data = reinterpret_cast<hegel_jank_fn_test_case_set_observation_data>(hegel_jank_find_symbol(bindings->library, "hegel_test_case_set_observation_data"));
  bindings->test_case_set_observation_metadata = reinterpret_cast<hegel_jank_fn_test_case_set_observation_metadata>(hegel_jank_find_symbol(bindings->library, "hegel_test_case_set_observation_metadata"));
  bindings->test_case_set_worker = reinterpret_cast<hegel_jank_fn_test_case_set_worker>(hegel_jank_find_symbol(bindings->library, "hegel_test_case_set_worker"));
  bindings->test_case_wants_detail = reinterpret_cast<hegel_jank_fn_test_case_wants_detail>(hegel_jank_find_symbol(bindings->library, "hegel_test_case_wants_detail"));
  bindings->test_case_wants_observation = reinterpret_cast<hegel_jank_fn_test_case_wants_observation>(hegel_jank_find_symbol(bindings->library, "hegel_test_case_wants_observation"));
  bindings->test_case_wants_output = reinterpret_cast<hegel_jank_fn_test_case_wants_output>(hegel_jank_find_symbol(bindings->library, "hegel_test_case_wants_output"));
  bindings->timezone_info = reinterpret_cast<hegel_jank_fn_timezone_info>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_info"));
  bindings->timezone_info_in = reinterpret_cast<hegel_jank_fn_timezone_info_in>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_info_in"));
  bindings->timezone_offset_at = reinterpret_cast<hegel_jank_fn_timezone_offset_at>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_offset_at"));
  bindings->timezone_offset_at_in = reinterpret_cast<hegel_jank_fn_timezone_offset_at_in>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_offset_at_in"));
  bindings->timezone_resolve = reinterpret_cast<hegel_jank_fn_timezone_resolve>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_resolve"));
  bindings->timezone_resolve_in = reinterpret_cast<hegel_jank_fn_timezone_resolve_in>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_resolve_in"));
  bindings->timezone_spec_free = reinterpret_cast<hegel_jank_fn_timezone_spec_free>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_spec_free"));
  bindings->timezone_spec_new = reinterpret_cast<hegel_jank_fn_timezone_spec_new>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_spec_new"));
  bindings->timezone_spec_set_legacy = reinterpret_cast<hegel_jank_fn_timezone_spec_set_legacy>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_spec_set_legacy"));
  bindings->timezone_spec_set_links = reinterpret_cast<hegel_jank_fn_timezone_spec_set_links>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_spec_set_links"));
  bindings->timezone_spec_set_names = reinterpret_cast<hegel_jank_fn_timezone_spec_set_names>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_spec_set_names"));
  bindings->timezone_spec_set_opaque = reinterpret_cast<hegel_jank_fn_timezone_spec_set_opaque>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_spec_set_opaque"));
  bindings->timezone_spec_set_source = reinterpret_cast<hegel_jank_fn_timezone_spec_set_source>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_spec_set_source"));
  bindings->timezone_spec_set_unknown = reinterpret_cast<hegel_jank_fn_timezone_spec_set_unknown>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_spec_set_unknown"));
  bindings->timezone_spec_validate = reinterpret_cast<hegel_jank_fn_timezone_spec_validate>(hegel_jank_find_symbol(bindings->library, "hegel_timezone_spec_validate"));
  bindings->tzdb_version = reinterpret_cast<hegel_jank_fn_tzdb_version>(hegel_jank_find_symbol(bindings->library, "hegel_tzdb_version"));
  bindings->unpause_faults = reinterpret_cast<hegel_jank_fn_unpause_faults>(hegel_jank_find_symbol(bindings->library, "hegel_unpause_faults"));
  bindings->validate_date = reinterpret_cast<hegel_jank_fn_validate_date>(hegel_jank_find_symbol(bindings->library, "hegel_validate_date"));
  bindings->validate_datetime = reinterpret_cast<hegel_jank_fn_validate_datetime>(hegel_jank_find_symbol(bindings->library, "hegel_validate_datetime"));
  bindings->validate_duration = reinterpret_cast<hegel_jank_fn_validate_duration>(hegel_jank_find_symbol(bindings->library, "hegel_validate_duration"));
  bindings->validate_offset = reinterpret_cast<hegel_jank_fn_validate_offset>(hegel_jank_find_symbol(bindings->library, "hegel_validate_offset"));
  bindings->validate_time = reinterpret_cast<hegel_jank_fn_validate_time>(hegel_jank_find_symbol(bindings->library, "hegel_validate_time"));
  bindings->validate_timestamp = reinterpret_cast<hegel_jank_fn_validate_timestamp>(hegel_jank_find_symbol(bindings->library, "hegel_validate_timestamp"));
  bindings->version = reinterpret_cast<hegel_jank_fn_version>(hegel_jank_find_symbol(bindings->library, "hegel_version"));
  bindings->zone_source_add_link = reinterpret_cast<hegel_jank_fn_zone_source_add_link>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_add_link"));
  bindings->zone_source_add_oracle = reinterpret_cast<hegel_jank_fn_zone_source_add_oracle>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_add_oracle"));
  bindings->zone_source_add_tzif = reinterpret_cast<hegel_jank_fn_zone_source_add_tzif>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_add_tzif"));
  bindings->zone_source_add_zone = reinterpret_cast<hegel_jank_fn_zone_source_add_zone>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_add_zone"));
  bindings->zone_source_bundled = reinterpret_cast<hegel_jank_fn_zone_source_bundled>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_bundled"));
  bindings->zone_source_declare = reinterpret_cast<hegel_jank_fn_zone_source_declare>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_declare"));
  bindings->zone_source_free = reinterpret_cast<hegel_jank_fn_zone_source_free>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_free"));
  bindings->zone_source_name = reinterpret_cast<hegel_jank_fn_zone_source_name>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_name"));
  bindings->zone_source_name_count = reinterpret_cast<hegel_jank_fn_zone_source_name_count>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_name_count"));
  bindings->zone_source_new = reinterpret_cast<hegel_jank_fn_zone_source_new>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_new"));
  bindings->zone_source_set_loader = reinterpret_cast<hegel_jank_fn_zone_source_set_loader>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_set_loader"));
  bindings->zone_source_set_version = reinterpret_cast<hegel_jank_fn_zone_source_set_version>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_set_version"));
  bindings->zone_source_version = reinterpret_cast<hegel_jank_fn_zone_source_version>(hegel_jank_find_symbol(bindings->library, "hegel_zone_source_version"));
  bindings->zoned_spec_free = reinterpret_cast<hegel_jank_fn_zoned_spec_free>(hegel_jank_find_symbol(bindings->library, "hegel_zoned_spec_free"));
  bindings->zoned_spec_new = reinterpret_cast<hegel_jank_fn_zoned_spec_new>(hegel_jank_find_symbol(bindings->library, "hegel_zoned_spec_new"));
  bindings->zoned_spec_set_ambiguous = reinterpret_cast<hegel_jank_fn_zoned_spec_set_ambiguous>(hegel_jank_find_symbol(bindings->library, "hegel_zoned_spec_set_ambiguous"));
  bindings->zoned_spec_set_civil_bounds = reinterpret_cast<hegel_jank_fn_zoned_spec_set_civil_bounds>(hegel_jank_find_symbol(bindings->library, "hegel_zoned_spec_set_civil_bounds"));
  bindings->zoned_spec_set_imaginary = reinterpret_cast<hegel_jank_fn_zoned_spec_set_imaginary>(hegel_jank_find_symbol(bindings->library, "hegel_zoned_spec_set_imaginary"));
  bindings->zoned_spec_set_instant_bounds = reinterpret_cast<hegel_jank_fn_zoned_spec_set_instant_bounds>(hegel_jank_find_symbol(bindings->library, "hegel_zoned_spec_set_instant_bounds"));
  bindings->zoned_spec_set_precision = reinterpret_cast<hegel_jank_fn_zoned_spec_set_precision>(hegel_jank_find_symbol(bindings->library, "hegel_zoned_spec_set_precision"));
  bindings->zoned_spec_validate = reinterpret_cast<hegel_jank_fn_zoned_spec_validate>(hegel_jank_find_symbol(bindings->library, "hegel_zoned_spec_validate"));
  hegel_jank_active_bindings = bindings;
  return bindings;
}

inline hegel_jank_bindings *hegel_jank_current_bindings()
{
  if(hegel_jank_active_bindings == nullptr) { throw std::runtime_error{"libhegel bindings are not loaded"}; }
  return hegel_jank_active_bindings;
}

inline std::int32_t hegel_jank_call_add_observability_callback(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_observability_callback arg1, void * arg2, std::uint8_t arg3, hegel_jank_hegel_observability_release arg4)
{
  return bindings->add_observability_callback(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_antithesis_setup_complete(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0)
{
  return bindings->antithesis_setup_complete(arg0);
}

inline std::int32_t hegel_jank_call_collection_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_collection * arg1)
{
  return bindings->collection_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_collection_more(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_collection * arg2, std::uint8_t * arg3)
{
  return bindings->collection_more(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_collection_reject(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_collection * arg2, hegel_jank_hegel_string * arg3)
{
  return bindings->collection_reject(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_context_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0)
{
  return bindings->context_free(arg0);
}

inline void hegel_jank_call_context_last_error(hegel_jank_bindings *bindings, void *destination, hegel_jank_hegel_context * arg0)
{
  *static_cast<hegel_jank_hegel_string *>(destination) = bindings->context_last_error(arg0);
}

inline hegel_jank_hegel_context * hegel_jank_call_context_new(hegel_jank_bindings *bindings)
{
  return bindings->context_new();
}

inline std::int32_t hegel_jank_call_context_set_error(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string arg1)
{
  return bindings->context_set_error(arg0, arg1);
}

inline std::int32_t hegel_jank_call_date_options_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_date_options * arg1)
{
  return bindings->date_options_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_date_options_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_date_options * * arg1)
{
  return bindings->date_options_new(arg0, arg1);
}

inline std::int32_t hegel_jank_call_date_options_set_months(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_date_options * arg1, std::uint32_t arg2)
{
  return bindings->date_options_set_months(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_date_options_set_weekdays(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_date_options * arg1, std::uint32_t arg2)
{
  return bindings->date_options_set_weekdays(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_event(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_string arg2)
{
  return bindings->event(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_event_value(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, double arg2, hegel_jank_hegel_string arg3)
{
  return bindings->event_value(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_failure_caveat(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_failure * arg1, hegel_jank_hegel_string * * arg2)
{
  return bindings->failure_caveat(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_failure_diagnostic(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_failure * arg1, hegel_jank_hegel_string * * arg2)
{
  return bindings->failure_diagnostic(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_failure_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_failure * arg1)
{
  return bindings->failure_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_failure_origin(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_failure * arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->failure_origin(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_failure_output(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_failure * arg1, hegel_jank_hegel_string * * arg2)
{
  return bindings->failure_output(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_failure_reproduction_blob(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_failure * arg1, hegel_jank_hegel_string * * arg2)
{
  return bindings->failure_reproduction_blob(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_format_date(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_date arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->format_date(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_format_datetime(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_datetime arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->format_datetime(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_format_duration(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_duration arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->format_duration(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_format_offset(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_offset arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->format_offset(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_format_span(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_span * arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->format_span(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_format_time(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_time arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->format_time(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_format_timestamp(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_timestamp arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->format_timestamp(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_format_zoned_datetime(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zoned_datetime * arg1, hegel_jank_hegel_string arg2, hegel_jank_hegel_string * arg3)
{
  return bindings->format_zoned_datetime(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_generate_boolean(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, double arg2, std::uint8_t arg3, std::uint8_t arg4, std::uint8_t * arg5)
{
  return bindings->generate_boolean(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_generate_bytes(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint64_t arg2, std::uint64_t arg3, hegel_jank_hegel_bytes_result * arg4)
{
  return bindings->generate_bytes(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_generate_bytes_result_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_bytes_result * arg1)
{
  return bindings->generate_bytes_result_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_generate_date(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_date arg2, hegel_jank_hegel_date arg3, hegel_jank_hegel_date_options * arg4, hegel_jank_hegel_date * arg5)
{
  return bindings->generate_date(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_generate_datetime(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_datetime arg2, hegel_jank_hegel_datetime arg3, std::uint32_t arg4, hegel_jank_hegel_datetime * arg5)
{
  return bindings->generate_datetime(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_generate_duration(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_duration arg2, hegel_jank_hegel_duration arg3, std::uint32_t arg4, hegel_jank_hegel_duration * arg5)
{
  return bindings->generate_duration(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_generate_float(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint32_t arg2, double arg3, double arg4, std::uint8_t arg5, std::uint8_t arg6, std::uint8_t arg7, std::uint8_t arg8, double arg9, double * arg10)
{
  return bindings->generate_float(arg0, arg1, arg2, arg3, arg4, arg5, arg6, arg7, arg8, arg9, arg10);
}

inline std::int32_t hegel_jank_call_generate_grammar(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_grammar * arg2, std::uint64_t arg3, hegel_jank_hegel_string * arg4)
{
  return bindings->generate_grammar(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_generate_integer(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::int64_t arg2, std::int64_t arg3, std::int64_t * arg4)
{
  return bindings->generate_integer(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_generate_integer_big(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint8_t * arg2, std::size_t arg3, std::uint8_t * arg4, std::size_t arg5, std::uint8_t * arg6, std::size_t arg7, std::size_t * arg8)
{
  return bindings->generate_integer_big(arg0, arg1, arg2, arg3, arg4, arg5, arg6, arg7, arg8);
}

inline std::int32_t hegel_jank_call_generate_ipv4(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint8_t * arg2)
{
  return bindings->generate_ipv4(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_generate_ipv6(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint8_t * arg2)
{
  return bindings->generate_ipv6(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_generate_offset(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::int32_t arg2, std::int32_t arg3, std::uint32_t arg4, std::uint8_t arg5, hegel_jank_hegel_offset * arg6)
{
  return bindings->generate_offset(arg0, arg1, arg2, arg3, arg4, arg5, arg6);
}

inline std::int32_t hegel_jank_call_generate_span(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_span_spec * arg2, hegel_jank_hegel_span * arg3)
{
  return bindings->generate_span(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_generate_string(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_string_generator * arg2, hegel_jank_hegel_string * arg3)
{
  return bindings->generate_string(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_generate_time(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_time arg2, hegel_jank_hegel_time arg3, std::uint32_t arg4, hegel_jank_hegel_time * arg5)
{
  return bindings->generate_time(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_generate_timestamp(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_timestamp arg2, hegel_jank_hegel_timestamp arg3, std::uint32_t arg4, hegel_jank_hegel_timestamp * arg5)
{
  return bindings->generate_timestamp(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_generate_timezone(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_timezone_spec * arg2, hegel_jank_hegel_string * arg3)
{
  return bindings->generate_timezone(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_generate_uuid(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint8_t arg2, std::uint8_t arg3, std::uint8_t * arg4)
{
  return bindings->generate_uuid(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_generate_zoned_datetime(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_timezone_spec * arg2, hegel_jank_hegel_zoned_spec * arg3, hegel_jank_hegel_zoned_datetime * arg4, hegel_jank_hegel_string * arg5)
{
  return bindings->generate_zoned_datetime(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_generate_zoned_datetime_for_zone(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_zone_source * arg2, hegel_jank_hegel_string arg3, hegel_jank_hegel_zoned_spec * arg4, hegel_jank_hegel_zoned_datetime * arg5)
{
  return bindings->generate_zoned_datetime_for_zone(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_grammar_builder_file(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_grammar_builder * arg1, std::size_t arg2, hegel_jank_hegel_string * arg3)
{
  return bindings->grammar_builder_file(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_grammar_builder_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_grammar_builder * arg1)
{
  return bindings->grammar_builder_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_grammar_builder_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string arg1, hegel_jank_hegel_grammar_builder * * arg2)
{
  return bindings->grammar_builder_new(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_grammar_builder_provide(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_grammar_builder * arg1, std::size_t arg2, hegel_jank_hegel_string * arg3)
{
  return bindings->grammar_builder_provide(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_grammar_draw_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_grammar_draw * arg1)
{
  return bindings->grammar_draw_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_grammar_draw_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_grammar * arg1, std::uint64_t arg2, hegel_jank_hegel_grammar_draw * * arg3)
{
  return bindings->grammar_draw_new(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_grammar_draw_next(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_grammar_draw * arg2, std::size_t * arg3)
{
  return bindings->grammar_draw_next(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_grammar_draw_provide(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_grammar_draw * arg1, hegel_jank_hegel_string arg2)
{
  return bindings->grammar_draw_provide(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_grammar_draw_result(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_grammar_draw * arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->grammar_draw_result(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_grammar_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_grammar * arg1)
{
  return bindings->grammar_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_grammar_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_grammar_builder * arg1, hegel_jank_hegel_string * arg2, std::uint64_t arg3, std::uint32_t arg4, hegel_jank_hegel_string_generator * arg5, hegel_jank_hegel_string * arg6, std::size_t arg7, hegel_jank_hegel_grammar * * arg8)
{
  return bindings->grammar_new(arg0, arg1, arg2, arg3, arg4, arg5, arg6, arg7, arg8);
}

inline std::int32_t hegel_jank_call_grammar_placeholder(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_grammar * arg1, hegel_jank_hegel_string arg2, hegel_jank_hegel_string * arg3)
{
  return bindings->grammar_placeholder(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_label_combine(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, std::uint64_t * arg1, std::size_t arg2, std::uint64_t * arg3)
{
  return bindings->label_combine(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_label_from_name(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string arg1, std::uint64_t * arg2)
{
  return bindings->label_from_name(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_mark_complete(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint32_t arg2, hegel_jank_hegel_string * arg3, hegel_jank_hegel_string * arg4, hegel_jank_hegel_string * arg5)
{
  return bindings->mark_complete(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_new_collection(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint64_t arg2, std::uint64_t arg3, hegel_jank_hegel_collection * * arg4)
{
  return bindings->new_collection(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_new_pool(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_pool * * arg2)
{
  return bindings->new_pool(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_new_recursion(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint64_t arg2, std::uint64_t arg3, hegel_jank_hegel_recursion * * arg4)
{
  return bindings->new_recursion(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_new_repeat(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_repeat * * arg2)
{
  return bindings->new_repeat(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_new_state_machine(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::int64_t arg2, std::int64_t arg3, std::int64_t arg4, hegel_jank_hegel_state_machine * * arg5)
{
  return bindings->new_state_machine(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_next_test_case(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_run * arg1, hegel_jank_hegel_test_case * * arg2)
{
  return bindings->next_test_case(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_note(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_string arg2)
{
  return bindings->note(arg0, arg1, arg2);
}

inline void hegel_jank_call_output_stderr(hegel_jank_bindings *bindings, void * arg0, char const * arg1, std::size_t arg2)
{
  bindings->output_stderr(arg0, arg1, arg2);
}

inline hegel_jank_hegel_output_callback hegel_jank_call_output_stderr_callback(hegel_jank_bindings *bindings)
{
  return bindings->output_stderr_callback();
}

inline std::int32_t hegel_jank_call_owned_string_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string * arg1)
{
  return bindings->owned_string_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_pause_faults(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1)
{
  return bindings->pause_faults(arg0, arg1);
}

inline std::int32_t hegel_jank_call_pool_add(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_pool * arg2, std::int64_t * arg3)
{
  return bindings->pool_add(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_pool_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_pool * arg1)
{
  return bindings->pool_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_pool_generate(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_pool * arg2, std::uint8_t arg3, std::int64_t * arg4)
{
  return bindings->pool_generate(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_pool_restore(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_pool * arg2, std::int64_t arg3)
{
  return bindings->pool_restore(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_printer_abort_speculative(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1)
{
  return bindings->printer_abort_speculative(arg0, arg1);
}

inline std::int32_t hegel_jank_call_printer_begin_group(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1, std::uint64_t arg2, hegel_jank_hegel_string arg3)
{
  return bindings->printer_begin_group(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_printer_begin_speculative(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1)
{
  return bindings->printer_begin_speculative(arg0, arg1);
}

inline std::int32_t hegel_jank_call_printer_breakable(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1, hegel_jank_hegel_string arg2)
{
  return bindings->printer_breakable(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_printer_comment(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1, hegel_jank_hegel_string arg2)
{
  return bindings->printer_comment(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_printer_commit_speculative(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1)
{
  return bindings->printer_commit_speculative(arg0, arg1);
}

inline std::int32_t hegel_jank_call_printer_deferred(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1, hegel_jank_hegel_printer * * arg2)
{
  return bindings->printer_deferred(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_printer_end_group(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1, hegel_jank_hegel_string arg2)
{
  return bindings->printer_end_group(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_printer_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1)
{
  return bindings->printer_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_printer_hard_break(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1)
{
  return bindings->printer_hard_break(arg0, arg1);
}

inline std::int32_t hegel_jank_call_printer_if_break(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1, hegel_jank_hegel_string arg2)
{
  return bindings->printer_if_break(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_printer_is_live(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1, std::uint8_t * arg2)
{
  return bindings->printer_is_live(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_printer_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer_options * arg1, hegel_jank_hegel_printer * * arg2)
{
  return bindings->printer_new(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_printer_options_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer_options * arg1)
{
  return bindings->printer_options_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_printer_options_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer_options * * arg1)
{
  return bindings->printer_options_new(arg0, arg1);
}

inline std::int32_t hegel_jank_call_printer_options_set_max_width(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer_options * arg1, std::uint64_t arg2)
{
  return bindings->printer_options_set_max_width(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_printer_reflow(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1, hegel_jank_hegel_reflow_options * arg2, hegel_jank_hegel_string arg3)
{
  return bindings->printer_reflow(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_printer_resolve(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1)
{
  return bindings->printer_resolve(arg0, arg1);
}

inline std::int32_t hegel_jank_call_printer_shift_indent(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1, std::int64_t arg2)
{
  return bindings->printer_shift_indent(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_printer_text(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1, hegel_jank_hegel_string arg2)
{
  return bindings->printer_text(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_printer_value(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer * arg1, hegel_jank_hegel_printer_value_result * arg2)
{
  return bindings->printer_value(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_printer_value_result_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_printer_value_result * arg1)
{
  return bindings->printer_value_result_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_recursion_branch(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_recursion * arg2, std::uint64_t arg3, std::uint8_t * arg4)
{
  return bindings->recursion_branch(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_recursion_finish(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_recursion * arg2)
{
  return bindings->recursion_finish(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_recursion_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_recursion * arg1)
{
  return bindings->recursion_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_recursion_leaf(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_recursion * arg2)
{
  return bindings->recursion_leaf(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_recursion_retry(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_recursion * arg2)
{
  return bindings->recursion_retry(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_reflow_options_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_reflow_options * arg1)
{
  return bindings->reflow_options_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_reflow_options_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_reflow_options * * arg1)
{
  return bindings->reflow_options_new(arg0, arg1);
}

inline std::int32_t hegel_jank_call_remove_observability_callback(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_observability_callback arg1, void * arg2)
{
  return bindings->remove_observability_callback(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_repeat_failed(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_repeat * arg2)
{
  return bindings->repeat_failed(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_repeat_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_repeat * arg1)
{
  return bindings->repeat_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_repeat_more(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_repeat * arg2, std::uint8_t * arg3)
{
  return bindings->repeat_more(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_run_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_run * arg1)
{
  return bindings->run_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_run_result(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_run * arg1, hegel_jank_hegel_run_result * * arg2)
{
  return bindings->run_result(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_run_result_error(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_run_result * arg1, hegel_jank_hegel_string * * arg2)
{
  return bindings->run_result_error(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_run_result_error_kind(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_run_result * arg1, std::int32_t * arg2, std::uint32_t * arg3)
{
  return bindings->run_result_error_kind(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_run_result_failure(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_run_result * arg1, std::size_t arg2, hegel_jank_hegel_failure * * arg3)
{
  return bindings->run_result_failure(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_run_result_failure_count(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_run_result * arg1, std::size_t * arg2)
{
  return bindings->run_result_failure_count(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_run_result_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_run_result * arg1)
{
  return bindings->run_result_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_run_result_status(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_run_result * arg1, std::int32_t * arg2)
{
  return bindings->run_result_status(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_run_set_observability_callback(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_run * arg1, hegel_jank_hegel_output_callback arg2, void * arg3)
{
  return bindings->run_set_observability_callback(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_run_start(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, hegel_jank_hegel_output_callback arg2, void * arg3, hegel_jank_hegel_run * * arg4)
{
  return bindings->run_start(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_run_start_blob(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, hegel_jank_hegel_string arg2, hegel_jank_hegel_output_callback arg3, void * arg4, hegel_jank_hegel_run * * arg5)
{
  return bindings->run_start_blob(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_set_default_profile(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string arg1)
{
  return bindings->set_default_profile(arg0, arg1);
}

inline std::int32_t hegel_jank_call_set_default_zone_source(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1)
{
  return bindings->set_default_zone_source(arg0, arg1);
}

inline std::int32_t hegel_jank_call_set_unicode_version(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string arg1)
{
  return bindings->set_unicode_version(arg0, arg1);
}

inline std::int32_t hegel_jank_call_settings_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1)
{
  return bindings->settings_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_settings_get_backend(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::int32_t * arg2)
{
  return bindings->settings_get_backend(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_database(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, hegel_jank_hegel_string * * arg2)
{
  return bindings->settings_get_database(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_derandomize(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t * arg2)
{
  return bindings->settings_get_derandomize(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_nondeterminism_strictness(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::int32_t * arg2)
{
  return bindings->settings_get_nondeterminism_strictness(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_observability(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, hegel_jank_hegel_string * * arg2)
{
  return bindings->settings_get_observability(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_observability_phases(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint32_t * arg2)
{
  return bindings->settings_get_observability_phases(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_phases(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint32_t * arg2)
{
  return bindings->settings_get_phases(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_print_blob(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t * arg2)
{
  return bindings->settings_get_print_blob(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_report_multiple_failures(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t * arg2)
{
  return bindings->settings_get_report_multiple_failures(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_seed(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint64_t * arg2, std::uint8_t * arg3)
{
  return bindings->settings_get_seed(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_settings_get_show_statistics(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t * arg2)
{
  return bindings->settings_get_show_statistics(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_stop_on_first_failure(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t * arg2)
{
  return bindings->settings_get_stop_on_first_failure(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_suppress_health_check(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint32_t * arg2)
{
  return bindings->settings_get_suppress_health_check(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_test_cases(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint64_t * arg2)
{
  return bindings->settings_get_test_cases(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_unbounded_choices(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t * arg2)
{
  return bindings->settings_get_unbounded_choices(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_get_verbosity(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::int32_t * arg2)
{
  return bindings->settings_get_verbosity(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * * arg1)
{
  return bindings->settings_new(arg0, arg1);
}

inline std::int32_t hegel_jank_call_settings_new_for_profile(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string arg1, hegel_jank_hegel_settings * * arg2)
{
  return bindings->settings_new_for_profile(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_register_profile(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string arg1, hegel_jank_hegel_settings * arg2)
{
  return bindings->settings_register_profile(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_backend(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint32_t arg2)
{
  return bindings->settings_set_backend(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_database(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->settings_set_database(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_database_key(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->settings_set_database_key(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_derandomize(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t arg2)
{
  return bindings->settings_set_derandomize(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_from_string(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, hegel_jank_hegel_string arg2, hegel_jank_hegel_string arg3)
{
  return bindings->settings_set_from_string(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_settings_set_nondeterminism_strictness(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint32_t arg2)
{
  return bindings->settings_set_nondeterminism_strictness(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_observability(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->settings_set_observability(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_observability_phases(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint32_t arg2)
{
  return bindings->settings_set_observability_phases(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_phases(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint32_t arg2)
{
  return bindings->settings_set_phases(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_print_blob(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t arg2)
{
  return bindings->settings_set_print_blob(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_report_multiple_failures(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t arg2)
{
  return bindings->settings_set_report_multiple_failures(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_seed(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint64_t arg2, std::uint8_t arg3)
{
  return bindings->settings_set_seed(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_settings_set_show_statistics(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t arg2)
{
  return bindings->settings_set_show_statistics(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_stop_on_first_failure(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t arg2)
{
  return bindings->settings_set_stop_on_first_failure(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_suppress_health_check(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint32_t arg2)
{
  return bindings->settings_set_suppress_health_check(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_test_cases(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint64_t arg2)
{
  return bindings->settings_set_test_cases(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_test_location(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, hegel_jank_hegel_string arg2, std::uint32_t arg3, hegel_jank_hegel_string arg4, hegel_jank_hegel_string arg5)
{
  return bindings->settings_set_test_location(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_settings_set_unbounded_choices(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint8_t arg2)
{
  return bindings->settings_set_unbounded_choices(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_settings_set_verbosity(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, std::uint32_t arg2)
{
  return bindings->settings_set_verbosity(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_span_spec_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_span_spec * arg1)
{
  return bindings->span_spec_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_span_spec_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_span_spec * * arg1)
{
  return bindings->span_spec_new(arg0, arg1);
}

inline std::int32_t hegel_jank_call_span_spec_set_sign(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_span_spec * arg1, std::uint32_t arg2)
{
  return bindings->span_spec_set_sign(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_span_spec_set_unit_bounds(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_span_spec * arg1, std::uint32_t arg2, std::int64_t arg3, std::int64_t arg4)
{
  return bindings->span_spec_set_unit_bounds(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_span_spec_validate(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_span_spec * arg1)
{
  return bindings->span_spec_validate(arg0, arg1);
}

inline std::int32_t hegel_jank_call_start_span(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint64_t arg2)
{
  return bindings->start_span(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_state_machine_add_invariant(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_state_machine * arg2, hegel_jank_hegel_string arg3, std::uint8_t arg4)
{
  return bindings->state_machine_add_invariant(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_state_machine_add_rule(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_state_machine * arg2, hegel_jank_hegel_string arg3, double arg4, std::int64_t * arg5, std::size_t arg6)
{
  return bindings->state_machine_add_rule(arg0, arg1, arg2, arg3, arg4, arg5, arg6);
}

inline std::int32_t hegel_jank_call_state_machine_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_state_machine * arg1)
{
  return bindings->state_machine_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_state_machine_next_group(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_state_machine * arg2, std::int64_t * arg3, std::int64_t * arg4)
{
  return bindings->state_machine_next_group(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_state_machine_next_rule(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_state_machine * arg2, std::int64_t arg3, std::int64_t * arg4)
{
  return bindings->state_machine_next_rule(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_state_machine_rule_rejected(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_state_machine * arg2, std::int64_t arg3)
{
  return bindings->state_machine_rule_rejected(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_state_machine_should_check_invariant(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_state_machine * arg2, std::int64_t arg3, std::uint8_t * arg4)
{
  return bindings->state_machine_should_check_invariant(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_state_machine_start(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_state_machine * arg2, std::int64_t * arg3)
{
  return bindings->state_machine_start(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_stop_span(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint8_t arg2)
{
  return bindings->stop_span(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_string_generator_domain(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, std::uint64_t arg1, hegel_jank_hegel_string_generator * * arg2)
{
  return bindings->string_generator_domain(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_string_generator_email(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string_generator * * arg1)
{
  return bindings->string_generator_email(arg0, arg1);
}

inline std::int32_t hegel_jank_call_string_generator_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string_generator * arg1)
{
  return bindings->string_generator_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_string_generator_regex(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string arg1, std::uint8_t arg2, hegel_jank_hegel_string_generator * arg3, hegel_jank_hegel_string_generator * * arg4)
{
  return bindings->string_generator_regex(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_string_generator_text(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, std::uint64_t arg1, std::uint64_t arg2, hegel_jank_hegel_string * arg3, std::uint32_t arg4, std::uint32_t arg5, hegel_jank_hegel_string * arg6, std::size_t arg7, hegel_jank_hegel_string * arg8, std::size_t arg9, hegel_jank_hegel_string arg10, hegel_jank_hegel_string arg11, hegel_jank_hegel_string_generator * * arg12)
{
  return bindings->string_generator_text(arg0, arg1, arg2, arg3, arg4, arg5, arg6, arg7, arg8, arg9, arg10, arg11, arg12);
}

inline std::int32_t hegel_jank_call_string_generator_url(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string_generator * * arg1)
{
  return bindings->string_generator_url(arg0, arg1);
}

inline std::int32_t hegel_jank_call_target(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, double arg2, hegel_jank_hegel_string arg3)
{
  return bindings->target(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_test_case_block(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint64_t arg2, hegel_jank_hegel_test_case * * arg3)
{
  return bindings->test_case_block(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_test_case_clone(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_test_case * * arg2)
{
  return bindings->test_case_clone(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_test_case_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1)
{
  return bindings->test_case_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_test_case_from_blob(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_settings * arg1, hegel_jank_hegel_string arg2, hegel_jank_hegel_output_callback arg3, void * arg4, hegel_jank_hegel_test_case * * arg5)
{
  return bindings->test_case_from_blob(arg0, arg1, arg2, arg3, arg4, arg5);
}

inline std::int32_t hegel_jank_call_test_case_printer(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_printer_options * arg2, hegel_jank_hegel_printer * * arg3)
{
  return bindings->test_case_printer(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_test_case_set_observation_data(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_string arg2)
{
  return bindings->test_case_set_observation_data(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_test_case_set_observation_metadata(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, hegel_jank_hegel_string arg2)
{
  return bindings->test_case_set_observation_metadata(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_test_case_set_worker(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::int64_t arg2)
{
  return bindings->test_case_set_worker(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_test_case_wants_detail(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint8_t * arg2)
{
  return bindings->test_case_wants_detail(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_test_case_wants_observation(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint8_t * arg2)
{
  return bindings->test_case_wants_observation(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_test_case_wants_output(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1, std::uint8_t * arg2)
{
  return bindings->test_case_wants_output(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_timezone_info(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string arg1, hegel_jank_hegel_timezone_info * arg2)
{
  return bindings->timezone_info(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_timezone_info_in(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, hegel_jank_hegel_string arg2, hegel_jank_hegel_timezone_info * arg3)
{
  return bindings->timezone_info_in(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_timezone_offset_at(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string arg1, hegel_jank_hegel_timestamp arg2, hegel_jank_hegel_timezone_offset * arg3)
{
  return bindings->timezone_offset_at(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_timezone_offset_at_in(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, hegel_jank_hegel_string arg2, hegel_jank_hegel_timestamp arg3, hegel_jank_hegel_timezone_offset * arg4)
{
  return bindings->timezone_offset_at_in(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_timezone_resolve(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string arg1, hegel_jank_hegel_datetime arg2, hegel_jank_hegel_timezone_resolution * arg3)
{
  return bindings->timezone_resolve(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_timezone_resolve_in(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, hegel_jank_hegel_string arg2, hegel_jank_hegel_datetime arg3, hegel_jank_hegel_timezone_resolution * arg4)
{
  return bindings->timezone_resolve_in(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_timezone_spec_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_timezone_spec * arg1)
{
  return bindings->timezone_spec_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_timezone_spec_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_timezone_spec * * arg1)
{
  return bindings->timezone_spec_new(arg0, arg1);
}

inline std::int32_t hegel_jank_call_timezone_spec_set_legacy(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_timezone_spec * arg1, std::uint8_t arg2)
{
  return bindings->timezone_spec_set_legacy(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_timezone_spec_set_links(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_timezone_spec * arg1, std::uint8_t arg2)
{
  return bindings->timezone_spec_set_links(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_timezone_spec_set_names(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_timezone_spec * arg1, hegel_jank_hegel_string * arg2, std::size_t arg3)
{
  return bindings->timezone_spec_set_names(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_timezone_spec_set_opaque(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_timezone_spec * arg1, std::uint8_t arg2)
{
  return bindings->timezone_spec_set_opaque(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_timezone_spec_set_source(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_timezone_spec * arg1, hegel_jank_hegel_zone_source * arg2)
{
  return bindings->timezone_spec_set_source(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_timezone_spec_set_unknown(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_timezone_spec * arg1, std::uint8_t arg2)
{
  return bindings->timezone_spec_set_unknown(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_timezone_spec_validate(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_timezone_spec * arg1)
{
  return bindings->timezone_spec_validate(arg0, arg1);
}

inline std::int32_t hegel_jank_call_tzdb_version(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string * arg1)
{
  return bindings->tzdb_version(arg0, arg1);
}

inline std::int32_t hegel_jank_call_unpause_faults(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_test_case * arg1)
{
  return bindings->unpause_faults(arg0, arg1);
}

inline std::int32_t hegel_jank_call_validate_date(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_date arg1, hegel_jank_hegel_date arg2, hegel_jank_hegel_date_options * arg3)
{
  return bindings->validate_date(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_validate_datetime(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_datetime arg1, hegel_jank_hegel_datetime arg2, std::uint32_t arg3)
{
  return bindings->validate_datetime(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_validate_duration(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_duration arg1, hegel_jank_hegel_duration arg2, std::uint32_t arg3)
{
  return bindings->validate_duration(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_validate_offset(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, std::int32_t arg1, std::int32_t arg2, std::uint32_t arg3, std::uint8_t arg4)
{
  return bindings->validate_offset(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_validate_time(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_time arg1, hegel_jank_hegel_time arg2, std::uint32_t arg3)
{
  return bindings->validate_time(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_validate_timestamp(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_timestamp arg1, hegel_jank_hegel_timestamp arg2, std::uint32_t arg3)
{
  return bindings->validate_timestamp(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_version(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_string * arg1)
{
  return bindings->version(arg0, arg1);
}

inline std::int32_t hegel_jank_call_zone_source_add_link(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, hegel_jank_hegel_string arg2, hegel_jank_hegel_string arg3)
{
  return bindings->zone_source_add_link(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_zone_source_add_oracle(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, hegel_jank_hegel_string arg2, hegel_jank_hegel_zone_oracle * arg3)
{
  return bindings->zone_source_add_oracle(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_zone_source_add_tzif(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, hegel_jank_hegel_string arg2, std::uint8_t * arg3, std::size_t arg4)
{
  return bindings->zone_source_add_tzif(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_zone_source_add_zone(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, hegel_jank_hegel_string arg2, hegel_jank_hegel_zone_data * arg3)
{
  return bindings->zone_source_add_zone(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_zone_source_bundled(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * * arg1)
{
  return bindings->zone_source_bundled(arg0, arg1);
}

inline std::int32_t hegel_jank_call_zone_source_declare(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, hegel_jank_hegel_string * arg2, std::size_t arg3)
{
  return bindings->zone_source_declare(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_zone_source_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1)
{
  return bindings->zone_source_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_zone_source_name(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, std::size_t arg2, hegel_jank_hegel_string * arg3)
{
  return bindings->zone_source_name(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_zone_source_name_count(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, std::size_t * arg2)
{
  return bindings->zone_source_name_count(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_zone_source_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * * arg1)
{
  return bindings->zone_source_new(arg0, arg1);
}

inline std::int32_t hegel_jank_call_zone_source_set_loader(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, hegel_jank_hegel_zone_loader arg2, void * arg3, hegel_jank_hegel_zone_loader_release arg4)
{
  return bindings->zone_source_set_loader(arg0, arg1, arg2, arg3, arg4);
}

inline std::int32_t hegel_jank_call_zone_source_set_version(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, hegel_jank_hegel_string arg2)
{
  return bindings->zone_source_set_version(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_zone_source_version(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zone_source * arg1, hegel_jank_hegel_string * arg2)
{
  return bindings->zone_source_version(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_zoned_spec_free(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zoned_spec * arg1)
{
  return bindings->zoned_spec_free(arg0, arg1);
}

inline std::int32_t hegel_jank_call_zoned_spec_new(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zoned_spec * * arg1)
{
  return bindings->zoned_spec_new(arg0, arg1);
}

inline std::int32_t hegel_jank_call_zoned_spec_set_ambiguous(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zoned_spec * arg1, std::uint32_t arg2)
{
  return bindings->zoned_spec_set_ambiguous(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_zoned_spec_set_civil_bounds(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zoned_spec * arg1, hegel_jank_hegel_datetime arg2, hegel_jank_hegel_datetime arg3)
{
  return bindings->zoned_spec_set_civil_bounds(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_zoned_spec_set_imaginary(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zoned_spec * arg1, std::uint32_t arg2)
{
  return bindings->zoned_spec_set_imaginary(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_zoned_spec_set_instant_bounds(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zoned_spec * arg1, hegel_jank_hegel_timestamp arg2, hegel_jank_hegel_timestamp arg3)
{
  return bindings->zoned_spec_set_instant_bounds(arg0, arg1, arg2, arg3);
}

inline std::int32_t hegel_jank_call_zoned_spec_set_precision(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zoned_spec * arg1, std::uint32_t arg2)
{
  return bindings->zoned_spec_set_precision(arg0, arg1, arg2);
}

inline std::int32_t hegel_jank_call_zoned_spec_validate(hegel_jank_bindings *bindings, hegel_jank_hegel_context * arg0, hegel_jank_hegel_zoned_spec * arg1)
{
  return bindings->zoned_spec_validate(arg0, arg1);
}

inline void *hegel_jank_null_pointer() { return nullptr; }
inline void *hegel_jank_alloc(std::size_t size) { return std::calloc(1, size == 0 ? 1 : size); }
inline void hegel_jank_free(void *pointer) { std::free(pointer); }
inline bool hegel_jank_null_pointer_p(void *pointer) { return pointer == nullptr; }
inline void *hegel_jank_read_pointer(void *pointer, std::size_t offset) { return *reinterpret_cast<void **>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_pointer(void *pointer, std::size_t offset, void *value) { *reinterpret_cast<void **>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline std::uint8_t hegel_jank_read_c_bool(void *pointer, std::size_t offset) { return *reinterpret_cast<std::uint8_t *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_bool(void *pointer, std::size_t offset, std::uint8_t value) { *reinterpret_cast<std::uint8_t *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline double hegel_jank_read_c_double(void *pointer, std::size_t offset) { return *reinterpret_cast<double *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_double(void *pointer, std::size_t offset, double value) { *reinterpret_cast<double *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline float hegel_jank_read_c_float(void *pointer, std::size_t offset) { return *reinterpret_cast<float *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_float(void *pointer, std::size_t offset, float value) { *reinterpret_cast<float *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline std::int16_t hegel_jank_read_c_int16(void *pointer, std::size_t offset) { return *reinterpret_cast<std::int16_t *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_int16(void *pointer, std::size_t offset, std::int16_t value) { *reinterpret_cast<std::int16_t *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline std::int32_t hegel_jank_read_c_int32(void *pointer, std::size_t offset) { return *reinterpret_cast<std::int32_t *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_int32(void *pointer, std::size_t offset, std::int32_t value) { *reinterpret_cast<std::int32_t *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline std::int64_t hegel_jank_read_c_int64(void *pointer, std::size_t offset) { return *reinterpret_cast<std::int64_t *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_int64(void *pointer, std::size_t offset, std::int64_t value) { *reinterpret_cast<std::int64_t *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline std::int8_t hegel_jank_read_c_int8(void *pointer, std::size_t offset) { return *reinterpret_cast<std::int8_t *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_int8(void *pointer, std::size_t offset, std::int8_t value) { *reinterpret_cast<std::int8_t *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline std::size_t hegel_jank_read_c_size(void *pointer, std::size_t offset) { return *reinterpret_cast<std::size_t *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_size(void *pointer, std::size_t offset, std::size_t value) { *reinterpret_cast<std::size_t *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline std::uint16_t hegel_jank_read_c_uint16(void *pointer, std::size_t offset) { return *reinterpret_cast<std::uint16_t *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_uint16(void *pointer, std::size_t offset, std::uint16_t value) { *reinterpret_cast<std::uint16_t *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline std::uint32_t hegel_jank_read_c_uint32(void *pointer, std::size_t offset) { return *reinterpret_cast<std::uint32_t *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_uint32(void *pointer, std::size_t offset, std::uint32_t value) { *reinterpret_cast<std::uint32_t *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline std::uint64_t hegel_jank_read_c_uint64(void *pointer, std::size_t offset) { return *reinterpret_cast<std::uint64_t *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_uint64(void *pointer, std::size_t offset, std::uint64_t value) { *reinterpret_cast<std::uint64_t *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline std::uint8_t hegel_jank_read_c_uint8(void *pointer, std::size_t offset) { return *reinterpret_cast<std::uint8_t *>(static_cast<std::uint8_t *>(pointer) + offset); }
inline void hegel_jank_write_c_uint8(void *pointer, std::size_t offset, std::uint8_t value) { *reinterpret_cast<std::uint8_t *>(static_cast<std::uint8_t *>(pointer) + offset) = value; }
inline std::string hegel_jank_read_utf8(void *pointer, std::size_t length) { return std::string{static_cast<char const *>(pointer), length}; }
inline std::size_t hegel_jank_utf8_size(::jank::runtime::object_ref value) { return ::jank::runtime::try_object<::jank::runtime::obj::persistent_string>(value)->data.size(); }
inline void *hegel_jank_string_dup(::jank::runtime::object_ref value) { auto string = ::jank::runtime::try_object<::jank::runtime::obj::persistent_string>(value); auto *result = static_cast<char *>(hegel_jank_alloc(string->data.size() + 1)); std::memcpy(result, string->data.data(), string->data.size()); result[string->data.size()] = '\0'; return result; }
inline std::string hegel_jank_native_string(void *pointer) { return pointer == nullptr ? std::string{} : std::string{static_cast<char const *>(pointer)}; }

inline std::uint64_t hegel_jank_to_uint64(::jank::runtime::object_ref value) { if(value.get_type() == ::jank::runtime::object_type::big_integer) { return ::jank::runtime::try_object<::jank::runtime::obj::big_integer>(value)->data.convert_to<std::uint64_t>(); } return ::jank::runtime::convert<std::uint64_t>::from_object(value); }

static_assert(std::is_standard_layout_v<hegel_jank_hegel_bytes_result>);
static_assert(sizeof(hegel_jank_hegel_bytes_result) == 16);
static_assert(alignof(hegel_jank_hegel_bytes_result) == 8);
static_assert(offsetof(hegel_jank_hegel_bytes_result, data) == 0);
static_assert(offsetof(hegel_jank_hegel_bytes_result, len) == 8);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_date>);
static_assert(sizeof(hegel_jank_hegel_date) == 8);
static_assert(alignof(hegel_jank_hegel_date) == 4);
static_assert(offsetof(hegel_jank_hegel_date, year) == 0);
static_assert(offsetof(hegel_jank_hegel_date, month) == 4);
static_assert(offsetof(hegel_jank_hegel_date, day) == 5);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_duration>);
static_assert(sizeof(hegel_jank_hegel_duration) == 16);
static_assert(alignof(hegel_jank_hegel_duration) == 8);
static_assert(offsetof(hegel_jank_hegel_duration, seconds) == 0);
static_assert(offsetof(hegel_jank_hegel_duration, nanoseconds) == 8);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_offset>);
static_assert(sizeof(hegel_jank_hegel_offset) == 8);
static_assert(alignof(hegel_jank_hegel_offset) == 4);
static_assert(offsetof(hegel_jank_hegel_offset, seconds) == 0);
static_assert(offsetof(hegel_jank_hegel_offset, known) == 4);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_printer_value_result>);
static_assert(sizeof(hegel_jank_hegel_printer_value_result) == 16);
static_assert(alignof(hegel_jank_hegel_printer_value_result) == 8);
static_assert(offsetof(hegel_jank_hegel_printer_value_result, data) == 0);
static_assert(offsetof(hegel_jank_hegel_printer_value_result, len) == 8);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_span>);
static_assert(sizeof(hegel_jank_hegel_span) == 80);
static_assert(alignof(hegel_jank_hegel_span) == 8);
static_assert(offsetof(hegel_jank_hegel_span, years) == 0);
static_assert(offsetof(hegel_jank_hegel_span, months) == 8);
static_assert(offsetof(hegel_jank_hegel_span, weeks) == 16);
static_assert(offsetof(hegel_jank_hegel_span, days) == 24);
static_assert(offsetof(hegel_jank_hegel_span, hours) == 32);
static_assert(offsetof(hegel_jank_hegel_span, minutes) == 40);
static_assert(offsetof(hegel_jank_hegel_span, seconds) == 48);
static_assert(offsetof(hegel_jank_hegel_span, milliseconds) == 56);
static_assert(offsetof(hegel_jank_hegel_span, microseconds) == 64);
static_assert(offsetof(hegel_jank_hegel_span, nanoseconds) == 72);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_string>);
static_assert(sizeof(hegel_jank_hegel_string) == 16);
static_assert(alignof(hegel_jank_hegel_string) == 8);
static_assert(offsetof(hegel_jank_hegel_string, data) == 0);
static_assert(offsetof(hegel_jank_hegel_string, len) == 8);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_time>);
static_assert(sizeof(hegel_jank_hegel_time) == 8);
static_assert(alignof(hegel_jank_hegel_time) == 4);
static_assert(offsetof(hegel_jank_hegel_time, hour) == 0);
static_assert(offsetof(hegel_jank_hegel_time, minute) == 1);
static_assert(offsetof(hegel_jank_hegel_time, second) == 2);
static_assert(offsetof(hegel_jank_hegel_time, nanosecond) == 4);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_timestamp>);
static_assert(sizeof(hegel_jank_hegel_timestamp) == 16);
static_assert(alignof(hegel_jank_hegel_timestamp) == 8);
static_assert(offsetof(hegel_jank_hegel_timestamp, second) == 0);
static_assert(offsetof(hegel_jank_hegel_timestamp, nanosecond) == 8);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_zone_oracle>);
static_assert(sizeof(hegel_jank_hegel_zone_oracle) == 40);
static_assert(alignof(hegel_jank_hegel_zone_oracle) == 8);
static_assert(offsetof(hegel_jank_hegel_zone_oracle, offset_at) == 0);
static_assert(offsetof(hegel_jank_hegel_zone_oracle, next_transition) == 8);
static_assert(offsetof(hegel_jank_hegel_zone_oracle, user_data) == 16);
static_assert(offsetof(hegel_jank_hegel_zone_oracle, first_year) == 24);
static_assert(offsetof(hegel_jank_hegel_zone_oracle, last_year) == 28);
static_assert(offsetof(hegel_jank_hegel_zone_oracle, after) == 32);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_zone_rule_date>);
static_assert(sizeof(hegel_jank_hegel_zone_rule_date) == 16);
static_assert(alignof(hegel_jank_hegel_zone_rule_date) == 4);
static_assert(offsetof(hegel_jank_hegel_zone_rule_date, kind) == 0);
static_assert(offsetof(hegel_jank_hegel_zone_rule_date, day) == 4);
static_assert(offsetof(hegel_jank_hegel_zone_rule_date, month) == 6);
static_assert(offsetof(hegel_jank_hegel_zone_rule_date, week) == 7);
static_assert(offsetof(hegel_jank_hegel_zone_rule_date, weekday) == 8);
static_assert(offsetof(hegel_jank_hegel_zone_rule_date, time) == 12);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_datetime>);
static_assert(sizeof(hegel_jank_hegel_datetime) == 16);
static_assert(alignof(hegel_jank_hegel_datetime) == 4);
static_assert(offsetof(hegel_jank_hegel_datetime, date) == 0);
static_assert(offsetof(hegel_jank_hegel_datetime, time) == 8);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_timezone_info>);
static_assert(sizeof(hegel_jank_hegel_timezone_info) == 32);
static_assert(alignof(hegel_jank_hegel_timezone_info) == 8);
static_assert(offsetof(hegel_jank_hegel_timezone_info, known) == 0);
static_assert(offsetof(hegel_jank_hegel_timezone_info, primary_name) == 8);
static_assert(offsetof(hegel_jank_hegel_timezone_info, is_link) == 24);
static_assert(offsetof(hegel_jank_hegel_timezone_info, rank) == 26);
static_assert(offsetof(hegel_jank_hegel_timezone_info, tags) == 28);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_timezone_offset>);
static_assert(sizeof(hegel_jank_hegel_timezone_offset) == 24);
static_assert(alignof(hegel_jank_hegel_timezone_offset) == 8);
static_assert(offsetof(hegel_jank_hegel_timezone_offset, offset_seconds) == 0);
static_assert(offsetof(hegel_jank_hegel_timezone_offset, offset_known) == 4);
static_assert(offsetof(hegel_jank_hegel_timezone_offset, is_dst) == 5);
static_assert(offsetof(hegel_jank_hegel_timezone_offset, abbreviation) == 8);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_timezone_resolution>);
static_assert(sizeof(hegel_jank_hegel_timezone_resolution) == 40);
static_assert(alignof(hegel_jank_hegel_timezone_resolution) == 8);
static_assert(offsetof(hegel_jank_hegel_timezone_resolution, kind) == 0);
static_assert(offsetof(hegel_jank_hegel_timezone_resolution, offset_before) == 4);
static_assert(offsetof(hegel_jank_hegel_timezone_resolution, offset_after) == 8);
static_assert(offsetof(hegel_jank_hegel_timezone_resolution, offset_seconds) == 12);
static_assert(offsetof(hegel_jank_hegel_timezone_resolution, offset_known) == 16);
static_assert(offsetof(hegel_jank_hegel_timezone_resolution, timestamp) == 24);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_zone_type>);
static_assert(sizeof(hegel_jank_hegel_zone_type) == 24);
static_assert(alignof(hegel_jank_hegel_zone_type) == 8);
static_assert(offsetof(hegel_jank_hegel_zone_type, utoff) == 0);
static_assert(offsetof(hegel_jank_hegel_zone_type, is_dst) == 4);
static_assert(offsetof(hegel_jank_hegel_zone_type, abbreviation) == 8);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_zone_data>);
static_assert(sizeof(hegel_jank_hegel_zone_data) == 144);
static_assert(alignof(hegel_jank_hegel_zone_data) == 8);
static_assert(offsetof(hegel_jank_hegel_zone_data, initial) == 0);
static_assert(offsetof(hegel_jank_hegel_zone_data, transitions) == 24);
static_assert(offsetof(hegel_jank_hegel_zone_data, transition_count) == 32);
static_assert(offsetof(hegel_jank_hegel_zone_data, after) == 40);
static_assert(offsetof(hegel_jank_hegel_zone_data, standard) == 48);
static_assert(offsetof(hegel_jank_hegel_zone_data, has_dst) == 72);
static_assert(offsetof(hegel_jank_hegel_zone_data, dst) == 80);
static_assert(offsetof(hegel_jank_hegel_zone_data, dst_start) == 104);
static_assert(offsetof(hegel_jank_hegel_zone_data, dst_end) == 120);
static_assert(offsetof(hegel_jank_hegel_zone_data, last_year) == 136);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_zone_transition>);
static_assert(sizeof(hegel_jank_hegel_zone_transition) == 32);
static_assert(alignof(hegel_jank_hegel_zone_transition) == 8);
static_assert(offsetof(hegel_jank_hegel_zone_transition, instant) == 0);
static_assert(offsetof(hegel_jank_hegel_zone_transition, local_type) == 8);

static_assert(std::is_standard_layout_v<hegel_jank_hegel_zoned_datetime>);
static_assert(sizeof(hegel_jank_hegel_zoned_datetime) == 56);
static_assert(alignof(hegel_jank_hegel_zoned_datetime) == 8);
static_assert(offsetof(hegel_jank_hegel_zoned_datetime, civil) == 0);
static_assert(offsetof(hegel_jank_hegel_zoned_datetime, offset_seconds) == 16);
static_assert(offsetof(hegel_jank_hegel_zoned_datetime, offset_known) == 20);
static_assert(offsetof(hegel_jank_hegel_zoned_datetime, fold) == 21);
static_assert(offsetof(hegel_jank_hegel_zoned_datetime, kind) == 24);
static_assert(offsetof(hegel_jank_hegel_zoned_datetime, offset_before) == 28);
static_assert(offsetof(hegel_jank_hegel_zoned_datetime, offset_after) == 32);
static_assert(offsetof(hegel_jank_hegel_zoned_datetime, timestamp) == 40);
